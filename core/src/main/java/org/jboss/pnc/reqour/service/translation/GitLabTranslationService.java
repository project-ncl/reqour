/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.translation;

import jakarta.enterprise.context.ApplicationScoped;

import org.jboss.pnc.reqour.config.ConfigConstants;
import org.jboss.pnc.reqour.config.GitLabProviderConfig;
import org.jboss.pnc.reqour.config.GitProvidersConfig;
import org.jboss.pnc.reqour.service.api.TranslationService;

import io.quarkus.arc.lookup.LookupIfProperty;
import lombok.extern.slf4j.Slf4j;

/**
 * Translation service used when the git provider is GitLab.
 */
@ApplicationScoped
@LookupIfProperty(name = ConfigConstants.GITLAB_PROVIDER_ENABLED, stringValue = ConfigConstants.TRUE)
@Slf4j
public class GitLabTranslationService implements TranslationService {

    private final GitLabProviderConfig gitLabProviderConfig;
    private final TranslationCommons translationCommons;
    private final GitLabInternalProjectPathSelector projectPathSelector;

    public GitLabTranslationService(
            GitProvidersConfig gitProvidersConfig,
            TranslationCommons translationCommons,
            GitLabInternalProjectPathSelector projectPathSelector) {
        this.gitLabProviderConfig = gitProvidersConfig.gitlab();
        this.translationCommons = translationCommons;
        this.projectPathSelector = projectPathSelector;
    }

    @Override
    public String externalToInternal(String externalUrl) {
        log.debug("Computing internal URL for external URL: {}", externalUrl);

        final String projectPath = translationCommons.parseProjectPathFromExternalUrl(externalUrl);
        final String internalProjectPath = projectPathSelector.computeInternalProjectPath(projectPath);
        final String internalUrl = TranslationCommons
                .interpolateTemplateWithProjectPath(gitLabProviderConfig.gitUrlInternalTemplate(), internalProjectPath);

        log.info("For external URL '{}' was computed corresponding internal URL as: '{}'", externalUrl, internalUrl);
        return internalUrl;
    }
}
