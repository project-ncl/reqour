/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.adjust.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jboss.pnc.reqour.adjust.AdjustTestUtils.assertSystemPropertiesContainExactly;
import static org.jboss.pnc.reqour.adjust.AdjustTestUtils.assertSystemPropertyHasValuesSortedByPriority;
import static org.jboss.pnc.reqour.adjust.common.TestDataFactory.TEST_BUILD_CATEGORY;
import static org.jboss.pnc.reqour.adjust.common.TestDataFactory.TEST_REST_HEADERS;
import static org.jboss.pnc.reqour.common.TestDataSupplier.TASK_ID;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import jakarta.inject.Inject;

import org.assertj.core.data.MapEntry;
import org.jboss.pnc.api.constants.BuildConfigurationParameterKeys;
import org.jboss.pnc.api.dto.Request;
import org.jboss.pnc.api.enums.AlignmentPreference;
import org.jboss.pnc.api.enums.BuildType;
import org.jboss.pnc.api.reqour.dto.AdjustRequest;
import org.jboss.pnc.api.reqour.dto.InternalGitRepositoryUrl;
import org.jboss.pnc.reqour.adjust.AdjustTestUtils;
import org.jboss.pnc.reqour.adjust.common.TestDataFactory;
import org.jboss.pnc.reqour.adjust.config.ReqourAdjusterConfig;
import org.jboss.pnc.reqour.adjust.profile.WithHomeVariableSet;
import org.jboss.pnc.reqour.common.utils.IOUtils;
import org.jboss.pnc.reqour.config.EnvironmentConfig;
import org.jboss.pnc.reqour.config.ReqourCoreConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;

@QuarkusTest
@TestProfile(WithHomeVariableSet.class)
class SbtProviderTest {

    @Inject
    ReqourAdjusterConfig config;

    @Inject
    ReqourCoreConfig coreConfig;

    @Inject
    AdjustTestUtils adjustTestUtils;

    static Path workdir;

    @BeforeAll
    static void beforeAll() {
        workdir = IOUtils.createTempRandomDirForAdjust();
    }

    @AfterAll
    static void afterAll() throws IOException {
        IOUtils.deleteTempDir(workdir);
    }

    @Test
    void computeAlignmentParametersOverrides_standardPersistentRequest_overridesCorrectly() {
        SbtProvider provider = new SbtProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.STANDARD_PERSISTENT_REQUEST,
                workdir,
                null,
                null,
                TestDataFactory.userLogger,
                config.manipulatorAuth());
        List<String> expectedOverrides = List.of(
                "-DrestMode=PERSISTENT",
                "-DversionIncrementalSuffix=pnc",
                "-DrestBrewPullActive=true",
                "-DrestHeaders=" + TEST_REST_HEADERS);

        List<String> actualOverrides = provider.computeAlignmentParametersOverrides();

        assertThat(actualOverrides).isEqualTo(expectedOverrides);
    }

    @Test
    void computeAlignmentParametersOverrides_standardTemporaryRequest_overridesCorrectly() {
        SbtProvider provider = new SbtProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.STANDARD_TEMPORARY_REQUEST,
                workdir,
                null,
                null,
                TestDataFactory.userLogger,
                config.manipulatorAuth());
        List<String> expectedOverrides = List.of(
                "-DrestMode=TEMPORARY",
                "-DversionIncrementalSuffix=temporary-pnc",
                "-DrestBrewPullActive=false",
                "-DrestHeaders=" + TEST_REST_HEADERS);

        List<String> actualOverrides = provider.computeAlignmentParametersOverrides();

        assertThat(actualOverrides).isEqualTo(expectedOverrides);
    }

    @Test
    void computeAlignmentParametersOverrides_servicePersistentRequest_overridesCorrectly() {
        SbtProvider provider = new SbtProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.TEST_PERSISTENT_REQUEST,
                workdir,
                null,
                null,
                TestDataFactory.userLogger,
                config.manipulatorAuth());
        List<String> expectedOverrides = List.of(
                "-DrestMode=TEST",
                "-DversionIncrementalSuffix=test-pnc",
                "-DrestBrewPullActive=true",
                "-DrestHeaders=" + TEST_REST_HEADERS);

        List<String> actualOverrides = provider.computeAlignmentParametersOverrides();

        assertThat(actualOverrides).isEqualTo(expectedOverrides);
    }

    @Test
    void computeAlignmentParametersOverrides_serviceTemporaryRequest_overridesCorrectly() {
        SbtProvider provider = new SbtProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.TEST_TEMPORARY_REQUEST,
                workdir,
                null,
                null,
                TestDataFactory.userLogger,
                config.manipulatorAuth());
        List<String> expectedOverrides = List.of(
                "-DrestMode=TEST_TEMPORARY",
                "-DversionIncrementalSuffix=test-temporary-pnc",
                "-DrestBrewPullActive=false",
                "-DrestHeaders=" + TEST_REST_HEADERS);

        List<String> actualOverrides = provider.computeAlignmentParametersOverrides();

        assertThat(actualOverrides).isEqualTo(expectedOverrides);
    }

    @Test
    void prepareCommand_standardTemporaryBuildWithPersistentAlignmentPreference_generatedCommandIsCorrect() {
        AdjustRequest adjustRequest = AdjustRequest.builder()
                .ref("v42.42.42")
                .callback(
                        Request.builder()
                                .method(Request.Method.POST)
                                .uri(URI.create("https://example.com/callback"))
                                .build())
                .sync(false)
                .originRepoUrl("https://github.com/repo/project")
                .buildConfigParameters(
                        Map.of(
                                BuildConfigurationParameterKeys.ALIGNMENT_PARAMETERS,
                                "-Doverride=user",
                                BuildConfigurationParameterKeys.BUILD_CATEGORY,
                                TEST_BUILD_CATEGORY))
                .tempBuild(true)
                .alignmentPreference(AlignmentPreference.PREFER_PERSISTENT)
                .taskId(TASK_ID)
                .buildType(BuildType.SBT)
                .pncDefaultAlignmentParameters("-Doverride=default")
                .brewPullActive(false)
                .internalUrl(
                        InternalGitRepositoryUrl.builder()
                                .readwriteUrl("https://gitlab.com/test-workspace/repo/project.git")
                                .readonlyUrl("https://gitlab.com/test-workspace/repo/project.git")
                                .build())
                .build();
        SbtProvider provider = new SbtProvider(
                config.alignment(),
                coreConfig.envs(),
                adjustRequest,
                workdir,
                null,
                null,
                TestDataFactory.userLogger,
                config.manipulatorAuth());

        List<String> command = provider.getPreparedCommand();
        Map<String, String> envs = provider.prepareExtraEnvs();

        assertThat(command).containsSequence(
                List.of(
                        config.alignment().scalaProviderConfig().sbtPath().toString()));
        assertSystemPropertiesContainExactly(
                command,
                Map.ofEntries(
                        MapEntry.entry("override", 3),
                        MapEntry.entry("restMode", 1),
                        MapEntry.entry("versionIncrementalSuffix", 1),
                        MapEntry.entry("restBrewPullActive", 1),
                        MapEntry.entry("restHeaders", 1),
                        MapEntry.entry("additionalAlignmentParam", 2)));
        assertSystemPropertyHasValuesSortedByPriority(command, "override", List.of("default", "user", "config"));
        assertSystemPropertyHasValuesSortedByPriority(command, "restMode", List.of("TEST_TEMPORARY_PREFER_PERSISTENT"));
        assertSystemPropertyHasValuesSortedByPriority(
                command,
                "versionIncrementalSuffix",
                List.of("test-temporary-pnc"));
        assertSystemPropertyHasValuesSortedByPriority(command, "restBrewPullActive", List.of("false"));
        assertSystemPropertyHasValuesSortedByPriority(
                command,
                "restHeaders",
                List.of(TEST_REST_HEADERS));
        assertSystemPropertyHasValuesSortedByPriority(
                command,
                "additionalAlignmentParam",
                List.of("overridable", "non-overridable"));

        assertThat(envs).containsKey(EnvironmentConfig.HOME_ENV_VARIABLE);
        assertThat(envs).containsEntry(EnvironmentConfig.HOME_ENV_VARIABLE, WithHomeVariableSet.HOME_VALUE);
        assertThat(envs).containsKey(EnvironmentConfig.LANG_ENV_VARIABLE);
        assertThat(envs).containsEntry(EnvironmentConfig.LANG_ENV_VARIABLE, WithHomeVariableSet.LANG_VALUE);
    }
}