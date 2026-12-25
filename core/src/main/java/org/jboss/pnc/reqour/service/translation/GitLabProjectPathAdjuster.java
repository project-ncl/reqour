/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.translation;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.jboss.pnc.reqour.config.ConfigConstants;
import org.jboss.pnc.reqour.config.GitProvidersConfig;
import org.jboss.pnc.reqour.config.ProjectPathRewritesConfig;
import org.jboss.pnc.reqour.service.api.ProjectPathAdjuster;

import io.quarkus.arc.lookup.LookupIfProperty;
import lombok.extern.slf4j.Slf4j;

@ApplicationScoped
@LookupIfProperty(name = ConfigConstants.GITLAB_PROVIDER_ENABLED, stringValue = ConfigConstants.TRUE)
@Slf4j
public class GitLabProjectPathAdjuster implements ProjectPathAdjuster {

    private final ProjectPathRewritesConfig projectPathRewritesConfig;

    @Inject
    public GitLabProjectPathAdjuster(GitProvidersConfig gitProvidersConfig) {
        this.projectPathRewritesConfig = gitProvidersConfig.gitlab().projectNameRewriteRules();
    }

    @Override
    public String adjustProjectPath(String projectPath) {
        if (projectPathRewritesConfig.rules().isEmpty()) {
            // no rules configured to be applied
            log.debug("No rules configured to be applied for project path adjustments.");
            return projectPath;
        }

        final String originalProjectPath = projectPath;
        for (var rule : projectPathRewritesConfig.rules().get()) {
            if (projectPath.startsWith(rule.prefix())) {
                projectPath = projectPath.replaceFirst(rule.prefix(), rule.replacer());
            }
        }

        if (!originalProjectPath.equals(projectPath)) {
            log.info("Project path ({}) has been adjusted to: {}", originalProjectPath, projectPath);
        }
        return projectPath;
    }
}
