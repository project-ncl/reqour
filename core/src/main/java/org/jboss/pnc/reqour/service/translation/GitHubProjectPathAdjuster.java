/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.translation;

import jakarta.enterprise.context.ApplicationScoped;

import org.jboss.pnc.reqour.config.ConfigConstants;
import org.jboss.pnc.reqour.service.api.ProjectPathAdjuster;

import io.quarkus.arc.lookup.LookupIfProperty;
import lombok.extern.slf4j.Slf4j;

@ApplicationScoped
@LookupIfProperty(name = ConfigConstants.GITLAB_PROVIDER_ENABLED, stringValue = ConfigConstants.TRUE)
@Slf4j
public class GitHubProjectPathAdjuster implements ProjectPathAdjuster {

    @Override
    public String adjustProjectPath(String projectPath) {
        // project path adjusting for GitHub is not needed nowadays
        return projectPath;
    }
}
