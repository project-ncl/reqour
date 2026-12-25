/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.translation;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.inject.Inject;

import org.jboss.pnc.reqour.common.TestDataSupplier;
import org.jboss.pnc.reqour.model.Project;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class GitLabInternalProjectPathSelectorTest {

    @InjectMock
    GitLabProjectPathAdjuster projectPathAdjuster;

    @Inject
    GitLabInternalProjectPathSelector selector;

    @Test
    void computeInternalProjectPath_pathIsAdjusted_prependsWorkspaceToAdjustedPath() {
        String projectPath = "foo/bar/repo";
        Mockito.when(projectPathAdjuster.adjustProjectPath(projectPath)).thenReturn("bar/repo");

        String internalProjectPath = selector.computeInternalProjectPath(projectPath);

        assertThat(internalProjectPath).isEqualTo(TestDataSupplier.InternalSCM.WORKSPACE_NAME + "/bar/repo");
    }

    @Test
    void computeInternalProjectPath_pathIsNotAdjusted_prependsWorkspaceToUnchangedPath() {
        String projectPath = "some-org/repo";
        Mockito.when(projectPathAdjuster.adjustProjectPath(projectPath)).thenReturn(projectPath);

        String internalProjectPath = selector.computeInternalProjectPath(projectPath);

        assertThat(internalProjectPath).isEqualTo(TestDataSupplier.InternalSCM.WORKSPACE_NAME + "/some-org/repo");
    }

    @Test
    void parseProjectPath_noOrganization_setsOnlyRepository() {
        Project project = GitLabInternalProjectPathSelector.parseProjectPath("repo");

        assertThat(project.getOrganization()).isNull();
        assertThat(project.getRepository()).isEqualTo("repo");
    }

    @Test
    void parseProjectPath_simpleOrganization_setsOrganizationAndRepository() {
        Project project = GitLabInternalProjectPathSelector.parseProjectPath("org/repo");

        assertThat(project.getOrganization()).isEqualTo("org");
        assertThat(project.getRepository()).isEqualTo("repo");
    }

    @Test
    void parseProjectPath_complexOrganization_setsEverythingBeforeLastSlashAsOrganization() {
        Project project = GitLabInternalProjectPathSelector.parseProjectPath("org/suborg/repo");

        assertThat(project.getOrganization()).isEqualTo("org/suborg");
        assertThat(project.getRepository()).isEqualTo("repo");
    }
}
