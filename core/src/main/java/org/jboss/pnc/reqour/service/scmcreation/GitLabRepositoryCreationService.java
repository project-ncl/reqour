/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.scmcreation;

import static org.jboss.pnc.reqour.service.translation.GitLabInternalProjectPathSelector.parseProjectPath;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.gitlab4j.api.models.Group;
import org.jboss.pnc.api.enums.InternalSCMCreationStatus;
import org.jboss.pnc.api.enums.ResultStatus;
import org.jboss.pnc.api.reqour.dto.InternalSCMCreationRequest;
import org.jboss.pnc.api.reqour.dto.InternalSCMCreationResponse;
import org.jboss.pnc.api.reqour.dto.ReqourCallback;
import org.jboss.pnc.reqour.config.ConfigConstants;
import org.jboss.pnc.reqour.config.GitLabProviderConfig;
import org.jboss.pnc.reqour.config.GitProvidersConfig;
import org.jboss.pnc.reqour.model.GitLabProjectCreationResult;
import org.jboss.pnc.reqour.model.Project;
import org.jboss.pnc.reqour.service.api.InternalSCMRepositoryCreationService;
import org.jboss.pnc.reqour.service.translation.GitLabInternalProjectPathSelector;
import org.jboss.pnc.reqour.service.translation.TranslationCommons;

import io.quarkus.arc.lookup.LookupIfProperty;
import lombok.extern.slf4j.Slf4j;

/**
 * Implementation of {@link InternalSCMRepositoryCreationService} using GitLab as its provider.
 */
@ApplicationScoped
@LookupIfProperty(name = ConfigConstants.GITLAB_PROVIDER_ENABLED, stringValue = ConfigConstants.TRUE)
@Slf4j
public class GitLabRepositoryCreationService implements InternalSCMRepositoryCreationService {

    private final GitLabProviderConfig gitLabProviderConfig;
    private final GitLabApiService gitlabApiService;
    private final GitLabInternalProjectPathSelector projectPathSelector;

    @Inject
    public GitLabRepositoryCreationService(
            GitProvidersConfig gitProvidersConfig,
            GitLabApiService gitlabApiService,
            GitLabInternalProjectPathSelector projectPathSelector) {
        this.gitLabProviderConfig = gitProvidersConfig.gitlab();
        this.gitlabApiService = gitlabApiService;
        this.projectPathSelector = projectPathSelector;
    }

    @Override
    public InternalSCMCreationResponse createInternalSCMRepository(InternalSCMCreationRequest creationRequest) {
        final String internalProjectPath = projectPathSelector.computeInternalProjectPath(creationRequest.getProject());

        final Project project = parseProjectPath(internalProjectPath);
        final Group projectParent = gitlabApiService
                .getOrCreateSubgroups(project.getOrganization());

        GitLabProjectCreationResult fetchedProjectResult = gitlabApiService.getOrCreateProject(
                project.getRepository(),
                projectParent.getId(),
                internalProjectPath);
        gitlabApiService.configureProtectedTags(
                fetchedProjectResult.project().getId(),
                fetchedProjectResult.status().equals(InternalSCMCreationStatus.SUCCESS_ALREADY_EXISTS));

        String projectReadonlyUrl = TranslationCommons.interpolateTemplateWithProjectPath(
                gitLabProviderConfig.readOnlyTemplate(),
                internalProjectPath);
        String projectReadwriteUrl = TranslationCommons.interpolateTemplateWithProjectPath(
                gitLabProviderConfig.readWriteTemplate(),
                internalProjectPath);
        log.debug("Readonly URL is: {}", projectReadonlyUrl);
        log.debug("Readwrite URL is: {}", projectReadwriteUrl);
        return InternalSCMCreationResponse.builder()
                .readonlyUrl(projectReadonlyUrl)
                .readwriteUrl(projectReadwriteUrl)
                .callback(ReqourCallback.builder().id(creationRequest.getTaskId()).status(ResultStatus.SUCCESS).build())
                .status(fetchedProjectResult.status())
                .build();
    }
}
