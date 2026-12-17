/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.api;

import org.jboss.pnc.reqour.config.ProjectPathRewritesConfig;

/**
 * Adjust a provided project path by appliying relevant rules (from {@link ProjectPathRewritesConfig}).
 */
public interface ProjectPathAdjuster {

    /**
     * Adjust a project path based on the rewrite rules ({@link ProjectPathRewritesConfig#rules}).
     * 
     * @param projectPath given project path to be adjusted by rewrite rules
     * @return project path rewritten by the rules
     */
    String adjustProjectPath(String projectPath);
}
