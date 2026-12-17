/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.translation;

import jakarta.enterprise.context.ApplicationScoped;

import org.jboss.pnc.reqour.config.ConfigConstants;
import org.jboss.pnc.reqour.config.GitHubProviderConfig;
import org.jboss.pnc.reqour.config.GitProvidersConfig;
import org.jboss.pnc.reqour.service.api.TranslationService;

import io.quarkus.arc.lookup.LookupIfProperty;
import lombok.extern.slf4j.Slf4j;

@ApplicationScoped
@LookupIfProperty(name = ConfigConstants.GITHUB_PROVIDER_ENABLED, stringValue = ConfigConstants.TRUE)
@Slf4j
public class GitHubTranslationService implements TranslationService {

    private final GitHubProviderConfig gitHubProviderConfig;
    private final TranslationCommons translationCommons;
    private final GitHubInternalProjectPathSelector projectPathSelector;

    public GitHubTranslationService(
            GitProvidersConfig gitProvidersConfig,
            TranslationCommons translationCommons,
            GitHubInternalProjectPathSelector projectPathSelector) {
        this.gitHubProviderConfig = gitProvidersConfig.github();
        this.translationCommons = translationCommons;
        this.projectPathSelector = projectPathSelector;
    }

    @Override
    public String externalToInternal(String externalUrl) {
        log.debug("Computing internal URL for external URL: {}", externalUrl);

        final String projectPath = translationCommons.parseProjectPathFromExternalUrl(externalUrl);
        final String internalProjectPath = projectPathSelector.computeInternalProjectPath(projectPath);
        final String internalUrl = TranslationCommons
                .interpolateTemplateWithProjectPath(gitHubProviderConfig.gitUrlInternalTemplate(), internalProjectPath);

        log.info("For external URL '{}' was computed corresponding internal URL as: '{}'", externalUrl, internalUrl);
        return internalUrl;
    }
}
