/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.scmcreation;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.inject.Inject;

import org.jboss.pnc.reqour.service.translation.GitLabProjectPathAdjuster;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class GitLabProjectPathAdjusterTest {

    @Inject
    GitLabProjectPathAdjuster projectPathModifier;

    @Test
    void adjustProjectPath_prefixNotPresent_leavesPathUnchanged() {
        String projectPath = "baz/qux/project";

        String adjusted = projectPathModifier.adjustProjectPath(projectPath);

        assertThat(adjusted).isEqualTo(projectPath);
    }

    @Test
    void adjustProjectPath_prefixAtTheBeginning_rewritesPath() {
        String projectPath = "foo/bar/project";

        String adjusted = projectPathModifier.adjustProjectPath(projectPath);

        assertThat(adjusted).isEqualTo("bar/project");
    }

    @Test
    void adjustProjectPath_prefixNotAtTheBeginning_leavesPathUnchanged() {
        String projectPath = "baz/foo/bar/project";

        String adjusted = projectPathModifier.adjustProjectPath(projectPath);

        assertThat(adjusted).isEqualTo(projectPath);
    }
}
