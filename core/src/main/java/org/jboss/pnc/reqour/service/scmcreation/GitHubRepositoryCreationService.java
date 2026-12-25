/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.scmcreation;

import static org.jboss.pnc.reqour.service.translation.GitLabInternalProjectPathSelector.parseProjectPath;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.jboss.pnc.api.enums.ResultStatus;
import org.jboss.pnc.api.reqour.dto.InternalSCMCreationRequest;
import org.jboss.pnc.api.reqour.dto.InternalSCMCreationResponse;
import org.jboss.pnc.api.reqour.dto.ReqourCallback;
import org.jboss.pnc.reqour.config.ConfigConstants;
import org.jboss.pnc.reqour.config.GitHubProviderConfig;
import org.jboss.pnc.reqour.config.GitProvidersConfig;
import org.jboss.pnc.reqour.model.GitHubProjectCreationResult;
import org.jboss.pnc.reqour.model.Project;
import org.jboss.pnc.reqour.service.api.InternalSCMRepositoryCreationService;
import org.jboss.pnc.reqour.service.translation.GitHubInternalProjectPathSelector;
import org.jboss.pnc.reqour.service.translation.TranslationCommons;

import io.quarkus.arc.lookup.LookupIfProperty;
import lombok.extern.slf4j.Slf4j;

/**
 * Implementation of {@link InternalSCMRepositoryCreationService} using GitHub as its provider.
 */
@ApplicationScoped
@LookupIfProperty(name = ConfigConstants.GITHUB_PROVIDER_ENABLED, stringValue = ConfigConstants.TRUE)
@Slf4j
public class GitHubRepositoryCreationService implements InternalSCMRepositoryCreationService {

    private final GitHubProviderConfig gitHubProviderConfig;
    private final GitHubApiService gitHubApiService;
    private final GitHubInternalProjectPathSelector projectPathSelector;

    @Inject
    public GitHubRepositoryCreationService(
            GitProvidersConfig gitProvidersConfig,
            GitHubApiService gitHubApiService,
            GitHubInternalProjectPathSelector projectPathSelector) {
        this.gitHubProviderConfig = gitProvidersConfig.github();
        this.gitHubApiService = gitHubApiService;
        this.projectPathSelector = projectPathSelector;
    }

    @Override
    public InternalSCMCreationResponse createInternalSCMRepository(InternalSCMCreationRequest creationRequest) {
        final String internalProjectPath = projectPathSelector.computeInternalProjectPath(creationRequest.getProject());
        final Project project = parseProjectPath(internalProjectPath);

        GitHubProjectCreationResult creationResult = gitHubApiService
                .getOrCreateInternalRepository(project.getRepository());
        return InternalSCMCreationResponse.builder()
                .readonlyUrl(
                        TranslationCommons.interpolateTemplateWithProjectPath(
                                gitHubProviderConfig.readOnlyTemplate(),
                                internalProjectPath))
                .readwriteUrl(
                        TranslationCommons.interpolateTemplateWithProjectPath(
                                gitHubProviderConfig.readWriteTemplate(),
                                internalProjectPath))
                .status(creationResult.status())
                .callback(ReqourCallback.builder().status(ResultStatus.SUCCESS).id(creationRequest.getTaskId()).build())
                .build();
    }
}
