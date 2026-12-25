/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.translation;

import static org.jboss.pnc.reqour.service.translation.TranslationCommons.GIT_SUFFIX;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.jboss.pnc.reqour.common.exceptions.InvalidProjectPathException;
import org.jboss.pnc.reqour.config.ConfigConstants;
import org.jboss.pnc.reqour.config.GitHubProviderConfig;
import org.jboss.pnc.reqour.config.GitProvidersConfig;
import org.jboss.pnc.reqour.model.Project;
import org.jboss.pnc.reqour.service.api.InternalProjectPathSelector;

import io.quarkus.arc.lookup.LookupIfProperty;
import lombok.extern.slf4j.Slf4j;

@ApplicationScoped
@LookupIfProperty(name = ConfigConstants.GITHUB_PROVIDER_ENABLED, stringValue = ConfigConstants.TRUE)
@Slf4j
public class GitHubInternalProjectPathSelector implements InternalProjectPathSelector {

    private final GitHubProviderConfig gitHubProviderConfig;
    private final GitHubProjectPathAdjuster projectPathAdjuster;

    @Inject
    public GitHubInternalProjectPathSelector(
            GitProvidersConfig gitProvidersConfig,
            GitHubProjectPathAdjuster projectPathAdjuster) {
        this.gitHubProviderConfig = gitProvidersConfig.github();
        this.projectPathAdjuster = projectPathAdjuster;
    }

    @Override
    public String computeInternalProjectPath(String projectPath) {
        log.debug("Computing internal project path for: {}", projectPath);

        projectPath = projectPathAdjuster.adjustProjectPath(projectPath);
        final Project parsedProjectPath = parseProjectPath(projectPath);
        final String adjustedRepositoryName = adjustRepositoryName(
                parsedProjectPath.getRepository(),
                parsedProjectPath.getOrganization(),
                gitHubProviderConfig.internalOrganizationName());
        final String adjustedProjectPath = String
                .format("%s/%s", gitHubProviderConfig.internalOrganizationName(), adjustedRepositoryName);

        log.info("Computed internal project path for {} is: {}", projectPath, adjustedProjectPath);
        return adjustedProjectPath;
    }

    public String adjustRepositoryName(String repository, String organization, String internalOrganization) {
        String repositoryWithoutGitSuffix = TranslationCommons.removeGitSuffix(repository);
        if (organization == null || organization.equals(internalOrganization)) {
            return repositoryWithoutGitSuffix;
        }
        return organization + "-" + repositoryWithoutGitSuffix;
    }

    /**
     * Parse the organization and repository from the provided project path.
     *
     * @param projectPath provided project path, e.g. 'project-ncl/pnc'
     * @return parsed representation of the project
     */
    public static Project parseProjectPath(String projectPath) {
        if (projectPath.endsWith(GIT_SUFFIX)) {
            projectPath = projectPath.replace(GIT_SUFFIX, "");
        }

        String[] projectPathSplit = projectPath.split("/", 3);

        if (projectPathSplit.length == 1) {
            return new Project(null, projectPath);
        }

        if (projectPathSplit.length == 2) {
            return new Project(projectPathSplit[0], projectPathSplit[1]);
        }

        throw new InvalidProjectPathException(
                String.format("Invalid project path given: '%s'. Expecting at most 1 '/'.", projectPath));
    }
}
