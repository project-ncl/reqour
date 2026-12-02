/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import org.jboss.pnc.common.log.LogSanitizer;
import org.jboss.pnc.reqour.config.ConfigUtils;
import org.jboss.pnc.reqour.config.GitLabProviderConfig;
import org.jboss.pnc.reqour.config.ReqourCoreConfig;
import org.jboss.pnc.reqour.service.translation.GitProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GitHttpsCredentialsTest {

    private static final String HOSTNAME = "gitlab.example.com";
    /** Randomly generated — not a real credential. */
    private static final String TOKEN = "glpat-ZZiUV8G4ehK6hcQJnGmlXkvp8TzE"; // HashiCorpIgnore
    private static final String EXPECTED_BASIC = Base64.getEncoder()
            .encodeToString(("oauth2:" + TOKEN).getBytes(StandardCharsets.UTF_8));

    private ConfigUtils configUtils;
    private ReqourCoreConfig config;
    private GitLabProviderConfig gitlab;

    @BeforeEach
    void setUp() {
        configUtils = mock(ConfigUtils.class);
        config = mock(ReqourCoreConfig.class, RETURNS_DEEP_STUBS);
        gitlab = config.git().gitProviders().gitlab();

        when(configUtils.getActiveGitProvider()).thenReturn(GitProvider.GITLAB);
        when(gitlab.httpsEnabled()).thenReturn(true);
        when(gitlab.hostname()).thenReturn(HOSTNAME);
        when(gitlab.token()).thenReturn(TOKEN);
        when(gitlab.extraGitEnv()).thenReturn(Map.of());
    }

    @Test
    void env_gitLabActiveWithToken_declaresFourGitConfigEntries() {
        Map<String, String> env = new GitHttpsCredentials(configUtils, config).env();

        assertThat(env).containsEntry("GIT_CONFIG_COUNT", "4")
                .containsEntry("GIT_CONFIG_KEY_0", "http.https://gitlab.example.com/.extraheader")
                .containsEntry("GIT_CONFIG_KEY_1", "url.https://gitlab.example.com/.insteadOf")
                .containsEntry("GIT_CONFIG_KEY_2", "url.https://gitlab.example.com/.insteadOf")
                .containsEntry("GIT_CONFIG_KEY_3", "credential.helper");
    }

    @Test
    void env_gitLabActiveWithToken_authenticatesWithBasicOauth2Header() {
        Map<String, String> env = new GitHttpsCredentials(configUtils, config).env();

        assertThat(env).containsEntry("GIT_CONFIG_VALUE_0", "Authorization: Basic " + EXPECTED_BASIC);
    }

    @Test
    void env_gitLabActiveWithToken_rewritesBothLegacySshForms() {
        Map<String, String> env = new GitHttpsCredentials(configUtils, config).env();

        assertThat(env).containsEntry("GIT_CONFIG_VALUE_1", "git@gitlab.example.com:")
                .containsEntry("GIT_CONFIG_VALUE_2", "ssh://git@gitlab.example.com/");
    }

    @Test
    void env_gitLabActiveWithToken_resetsCredentialHelperList() {
        Map<String, String> env = new GitHttpsCredentials(configUtils, config).env();

        assertThat(env).containsEntry("GIT_CONFIG_VALUE_3", "");
    }

    @Test
    void env_gitLabActiveWithToken_disablesTerminalPrompt() {
        Map<String, String> env = new GitHttpsCredentials(configUtils, config).env();

        assertThat(env).containsEntry("GIT_TERMINAL_PROMPT", "0");
    }

    @Test
    void env_gitHubActive_returnsEmptyMap() {
        when(configUtils.getActiveGitProvider()).thenReturn(GitProvider.GITHUB);

        assertThat(new GitHttpsCredentials(configUtils, config).env()).isEmpty();
    }

    @Test
    void env_httpsDisabled_returnsEmptyMap() {
        when(gitlab.httpsEnabled()).thenReturn(false);

        assertThat(new GitHttpsCredentials(configUtils, config).env()).isEmpty();
    }

    @Test
    void env_blankToken_returnsEmptyMap() {
        when(gitlab.token()).thenReturn("   ");

        assertThat(new GitHttpsCredentials(configUtils, config).env()).isEmpty();
    }

    @Test
    void env_extraGitEnvConfigured_mergesItIntoTheResult() {
        when(gitlab.extraGitEnv()).thenReturn(Map.of("HTTPS_PROXY", "http://proxy:3128"));

        Map<String, String> env = new GitHttpsCredentials(configUtils, config).env();

        assertThat(env).containsEntry("HTTPS_PROXY", "http://proxy:3128").containsEntry("GIT_CONFIG_COUNT", "4");
    }

    @Test
    void construction_extraGitEnvDefiningGitConfigVariable_isRejected() {
        when(gitlab.extraGitEnv()).thenReturn(Map.of("GIT_CONFIG_COUNT", "9"));

        assertThatThrownBy(() -> new GitHttpsCredentials(configUtils, config))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("GIT_CONFIG_COUNT");
    }

    @Test
    void env_loggedThroughLogSanitizer_doesNotContainTheCredential() {
        Map<String, String> env = new GitHttpsCredentials(configUtils, config).env();

        String masked = LogSanitizer.maskKnownSecrets(env.toString());

        assertThat(masked).doesNotContain(EXPECTED_BASIC).contains("[REDACTED]");
    }
}
