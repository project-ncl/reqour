/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.translation;

import static org.jboss.pnc.reqour.service.translation.TranslationCommons.GIT_SUFFIX;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.jboss.pnc.reqour.config.ConfigConstants;
import org.jboss.pnc.reqour.config.GitLabProviderConfig;
import org.jboss.pnc.reqour.config.GitProvidersConfig;
import org.jboss.pnc.reqour.model.Project;
import org.jboss.pnc.reqour.service.api.InternalProjectPathSelector;

import io.quarkus.arc.lookup.LookupIfProperty;
import lombok.extern.slf4j.Slf4j;

@ApplicationScoped
@LookupIfProperty(name = ConfigConstants.GITLAB_PROVIDER_ENABLED, stringValue = ConfigConstants.TRUE)
@Slf4j
public class GitLabInternalProjectPathSelector implements InternalProjectPathSelector {

    private final GitLabProviderConfig gitLabProviderConfig;
    private final GitLabProjectPathAdjuster projectPathAdjuster;

    @Inject
    public GitLabInternalProjectPathSelector(
            GitProvidersConfig gitProvidersConfig,
            GitLabProjectPathAdjuster projectPathAdjuster) {
        this.gitLabProviderConfig = gitProvidersConfig.gitlab();
        this.projectPathAdjuster = projectPathAdjuster;
    }

    @Override
    public String computeInternalProjectPath(String projectPath) {
        log.debug("Computing internal project path for: {}", projectPath);

        final String workspace = gitLabProviderConfig.workspaceName();
        final String projectPathInsideWorkspace = computeProjectPathInsideInternalWorkspace(projectPath);
        final String fullWorkspacePath = workspace + "/" + projectPathInsideWorkspace;

        log.info(
                "Computed internal project path for {} in the internal workspace ({}) is: {}",
                projectPath,
                workspace,
                fullWorkspacePath);
        return fullWorkspacePath;
    }

    private String computeProjectPathInsideInternalWorkspace(String projectPath) {
        projectPath = projectPathAdjuster.adjustProjectPath(projectPath);
        Project parsedProjectPathInWorkspace = parseProjectPath(projectPath);

        // in case the repository is inside the internal workspace, do omit its organization completely
        return subgroupNameIsEmptyOrMatchesWorkspace(parsedProjectPathInWorkspace.getOrganization())
                ? parsedProjectPathInWorkspace.getRepository()
                : projectPath;
    }

    private boolean subgroupNameIsEmptyOrMatchesWorkspace(String subgroupName) {
        return subgroupName == null || subgroupName.equals(gitLabProviderConfig.workspaceName());
    }

    public static Project parseProjectPath(String projectPath) {
        if (projectPath.endsWith(GIT_SUFFIX)) {
            projectPath = projectPath.replace(GIT_SUFFIX, "");
        }

        int lastSlashIndex = projectPath.lastIndexOf('/');

        if (lastSlashIndex < 0) {
            return new Project(null, projectPath);
        }

        return new Project(projectPath.substring(0, lastSlashIndex), projectPath.substring(lastSlashIndex + 1));
    }
}
