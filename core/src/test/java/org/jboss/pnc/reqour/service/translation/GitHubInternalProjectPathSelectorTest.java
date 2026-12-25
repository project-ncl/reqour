/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.translation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.jboss.pnc.reqour.common.exceptions.InvalidProjectPathException;
import org.jboss.pnc.reqour.model.Project;
import org.junit.jupiter.api.Test;

class GitHubInternalProjectPathSelectorTest {

    @Test
    void parseProjectPath_noOrganization_setsOnlyRepository() {
        Project project = GitHubInternalProjectPathSelector.parseProjectPath("repo");

        assertThat(project.getOrganization()).isNull();
        assertThat(project.getRepository()).isEqualTo("repo");
    }

    @Test
    void parseProjectPath_simpleOrganization_setsOrganizationAndRepository() {
        Project project = GitHubInternalProjectPathSelector.parseProjectPath("org/repo");

        assertThat(project.getOrganization()).isEqualTo("org");
        assertThat(project.getRepository()).isEqualTo("repo");
    }

    @Test
    void parseProjectPath_complexOrganization_isInvalid() {
        assertThatThrownBy(() -> GitHubInternalProjectPathSelector.parseProjectPath("org/suborg/repo"))
                .isInstanceOf(InvalidProjectPathException.class);
    }
}