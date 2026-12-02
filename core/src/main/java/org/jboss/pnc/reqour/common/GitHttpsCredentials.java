/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.common;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.jboss.pnc.reqour.config.ConfigUtils;
import org.jboss.pnc.reqour.config.GitLabProviderConfig;
import org.jboss.pnc.reqour.config.ReqourCoreConfig;
import org.jboss.pnc.reqour.service.translation.GitProvider;

import io.quarkus.runtime.Startup;

/**
 * Environment that makes git subprocesses talk to the internal GitLab instance over HTTPS: a URL-scoped
 * {@code http.<url>.extraheader} for authentication, {@code url.<url>.insteadOf} entries that redirect legacy SSH URLs
 * of the same host, and a reset of the credential-helper list so authentication cannot fall back to the image's system
 * config. Empty when GitLab is not the active provider, HTTPS is disabled, or there is no token, so GitHub deployments
 * are unaffected.
 * <p>
 * This is the only owner of the {@code GIT_CONFIG_*} variables: a second writer would collide on the indices and
 * silently drop entries.
 */
@ApplicationScoped
@Startup
public class GitHttpsCredentials {

    static final String GIT_CONFIG_PREFIX = "GIT_CONFIG_";

    private final ConfigUtils configUtils;
    private final ReqourCoreConfig config;

    private volatile Map<String, String> env;

    @Inject
    public GitHttpsCredentials(ConfigUtils configUtils, ReqourCoreConfig config) {
        this.configUtils = configUtils;
        this.config = config;
        validateExtraGitEnv(config.git().gitProviders().gitlab().extraGitEnv());
    }

    /**
     * Environment to be merged into every git subprocess. Immutable, and computed once on first use: the active git
     * provider is only known at that point, and reading it eagerly would turn a deployment with no provider enabled
     * into a bean-construction failure.
     *
     * @return the git configuration environment, or an empty map when HTTPS access is not applicable
     */
    public Map<String, String> env() {
        Map<String, String> result = env;
        if (result == null) {
            result = buildEnv();
            env = result;
        }
        return result;
    }

    private Map<String, String> buildEnv() {
        if (configUtils.getActiveGitProvider() != GitProvider.GITLAB) {
            return Map.of();
        }

        GitLabProviderConfig gitlab = config.git().gitProviders().gitlab();
        if (!gitlab.httpsEnabled() || gitlab.token() == null || gitlab.token().isBlank()) {
            return Map.of();
        }

        return buildEnv(gitlab.hostname(), gitlab.token(), gitlab.extraGitEnv());
    }

    /**
     * Composes the git configuration environment for the given GitLab host.
     *
     * @param hostname hostname of the GitLab instance, without scheme
     * @param token GitLab token sent as HTTP basic credentials of the {@code oauth2} user
     * @param extraGitEnv additional environment variables to merge in, see
     *        {@link GitLabProviderConfig#extraGitEnv()}
     * @return immutable environment for a git subprocess
     */
    static Map<String, String> buildEnv(String hostname, String token, Map<String, String> extraGitEnv) {
        String base = "https://" + hostname + "/";

        Map<String, String> env = new LinkedHashMap<>();
        env.put("GIT_CONFIG_COUNT", "4");
        // Authentication: the token travels in a header, so it is never in argv, in .git/config, in a remote URL, or
        // in git's own error output. It is URL-scoped, so only the GitLab host ever receives it.
        env.put("GIT_CONFIG_KEY_0", "http." + base + ".extraheader");
        env.put("GIT_CONFIG_VALUE_0", "Authorization: Basic " + basicCredentials(token));
        // Legacy internal URLs: every existing BuildConfig still stores the SSH form, and git rewrites it at use time.
        env.put("GIT_CONFIG_KEY_1", "url." + base + ".insteadOf");
        env.put("GIT_CONFIG_VALUE_1", "git@" + hostname + ":");
        env.put("GIT_CONFIG_KEY_2", "url." + base + ".insteadOf");
        env.put("GIT_CONFIG_VALUE_2", "ssh://git@" + hostname + "/");
        // An empty value resets the credential-helper list, so a helper in the image's /etc/gitconfig (which git reads
        // even with no HOME) cannot be consulted and authentication stays deterministic.
        env.put("GIT_CONFIG_KEY_3", "credential.helper");
        env.put("GIT_CONFIG_VALUE_3", "");
        // Fail fast on an authentication failure instead of blocking on a prompt.
        env.put("GIT_TERMINAL_PROMPT", "0");
        env.putAll(extraGitEnv);

        return Collections.unmodifiableMap(env);
    }

    static void validateExtraGitEnv(Map<String, String> extraGitEnv) {
        extraGitEnv.keySet().stream().filter(key -> key.startsWith(GIT_CONFIG_PREFIX)).findFirst().ifPresent(key -> {
            throw new IllegalArgumentException(
                    String.format(
                            "extra-git-env must not define '%s': the %s* variables are owned by %s",
                            key,
                            GIT_CONFIG_PREFIX,
                            GitHttpsCredentials.class.getSimpleName()));
        });
    }

    private static String basicCredentials(String token) {
        return Base64.getEncoder().encodeToString(("oauth2:" + token).getBytes(StandardCharsets.UTF_8));
    }
}
