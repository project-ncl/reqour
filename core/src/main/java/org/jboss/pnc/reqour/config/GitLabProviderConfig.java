/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.config;

import java.util.Map;

import io.smallrye.config.WithDefault;
import io.smallrye.config.WithName;

/**
 * Git provider configuration specific for {@link org.jboss.pnc.reqour.service.translation.GitProvider#GITLAB}.
 */
public interface GitLabProviderConfig extends GitProviderConfig {

    @WithName("workspace")
    String workspaceName();

    long workspaceId();

    /**
     * Whether git subprocesses talk to this GitLab instance over HTTPS, authenticated with {@link #token()}, instead
     * of over SSH. Setting it to {@code false} is the rollback switch: no git configuration is injected and git
     * behaves exactly as it did before HTTPS support was added.
     *
     * @see org.jboss.pnc.reqour.common.GitHttpsCredentials
     */
    @WithDefault("true")
    boolean httpsEnabled();

    /**
     * Extra environment variables passed to every git subprocess, e.g. {@code HTTPS_PROXY}, {@code NO_PROXY} or
     * {@code GIT_SSL_CAINFO}. Needed because git subprocesses run with a cleared environment, so a proxy or a custom
     * CA bundle can only be configured here. Defining {@code GIT_CONFIG_*} here is rejected: those variables are owned
     * by {@link org.jboss.pnc.reqour.common.GitHttpsCredentials} alone, and a second writer would silently drop
     * entries through index collisions.
     */
    Map<String, String> extraGitEnv();
}
