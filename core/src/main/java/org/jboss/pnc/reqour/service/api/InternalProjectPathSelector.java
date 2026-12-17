/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.api;

/**
 * Selector of the internal project path from a provided project path.
 */
public interface InternalProjectPathSelector {

    /**
     * Gets a project path provided by a user, e.g. {@value my-org/my-suborg/my-repo}, and computes its corredponding
     * internal project path (including the internal workspace), e.g.
     * {@value internal-workspace/my-org/my-suborg/my-repo}.
     * 
     * @param projectPath project path provided by a user
     * @return computed internal project path (including internal workspace)
     */
    String computeInternalProjectPath(String projectPath);
}
