/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.adjust.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jboss.pnc.reqour.adjust.AdjustTestUtils.assertSystemPropertiesContainExactly;
import static org.jboss.pnc.reqour.adjust.AdjustTestUtils.assertSystemPropertyHasValuesSortedByPriority;
import static org.jboss.pnc.reqour.adjust.common.TestDataFactory.TEST_BUILD_CATEGORY;
import static org.jboss.pnc.reqour.adjust.common.TestDataFactory.TEST_REST_HEADERS;
import static org.jboss.pnc.reqour.common.TestDataSupplier.TASK_ID;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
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
import org.jboss.pnc.api.reqour.dto.ManipulatorResult;
import org.jboss.pnc.api.reqour.dto.RemovedRepository;
import org.jboss.pnc.api.reqour.dto.VersioningState;
import org.jboss.pnc.reqour.adjust.AdjustTestUtils;
import org.jboss.pnc.reqour.adjust.common.TestDataFactory;
import org.jboss.pnc.reqour.adjust.config.ReqourAdjusterConfig;
import org.jboss.pnc.reqour.adjust.model.GradleAlignmentResultFile;
import org.jboss.pnc.reqour.adjust.service.CommonManipulatorResultExtractor;
import org.jboss.pnc.reqour.adjust.utils.AdjustmentSystemPropertiesUtils;
import org.jboss.pnc.reqour.adjust.utils.GradleCommands;
import org.jboss.pnc.reqour.adjust.utils.ScriptPrefetcher;
import org.jboss.pnc.reqour.common.exceptions.ResourceNotFoundException;
import org.jboss.pnc.reqour.common.utils.IOUtils;
import org.jboss.pnc.reqour.config.EnvironmentConfig;
import org.jboss.pnc.reqour.config.ReqourCoreConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class GradleProviderTest {

    @Inject
    ReqourAdjusterConfig config;

    @Inject
    ReqourCoreConfig coreConfig;

    @Inject
    AdjustTestUtils adjustTestUtils;

    @Inject
    CommonManipulatorResultExtractor resultExtractor;

    @InjectMock
    GradleCommands gradleCommands;

    @Inject
    ScriptPrefetcher scriptPrefetcher;

    static Path workdir;

    @BeforeEach
    void setUp() {
        workdir = IOUtils.createTempRandomDirForAdjust();
        Mockito.reset(gradleCommands);
    }

    @AfterEach
    void afterEach() throws IOException {
        IOUtils.deleteTempDir(workdir);
    }

    @Test
    void obtainManipulatorResult_gmeDisabledUserProvidedOnlyVersioningFile_versioningReadButRemovedRepositoriesEmpty()
            throws IOException {
        Files.copy(
                Path.of(adjustTestUtils.getGradleProviderResourcesLocation())
                        .resolve(GradleAlignmentResultFile.GME_DISABLED.getGmeAlignmentResultFile()),
                workdir.resolve(GradleAlignmentResultFile.GME_DISABLED.getGmeAlignmentResultFile()));

        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.MANIPULATOR_DISABLED_REQUEST,
                workdir,
                null,
                null,
                resultExtractor,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
                config.manipulatorAuth());
        VersioningState expectedVersioningState = VersioningState.builder()
                .executionRootName("foo")
                .executionRootVersion("1.0.42.Final-rebuild-00001")
                .build();

        ManipulatorResult manipulatorResult = provider.obtainManipulatorResult();

        assertThat(manipulatorResult.getVersioningState()).isEqualTo(expectedVersioningState);
        assertThat(manipulatorResult.getRemovedRepositories()).isEmpty();
    }

    @Test
    void obtainManipulatorResult_gmeDisabledUserProvidedVersioningFileAndProjectVersionOverridden_resultCombined()
            throws IOException {
        Files.copy(
                Path.of(adjustTestUtils.getGradleProviderResourcesLocation())
                        .resolve(GradleAlignmentResultFile.GME_DISABLED.getGmeAlignmentResultFile()),
                workdir.resolve(GradleAlignmentResultFile.GME_DISABLED.getGmeAlignmentResultFile()));
        Files.writeString(
                Path.of(
                        workdir.toString(),
                        GradleAlignmentResultFile.GME_DISABLED.getGmeAlignmentResultFile().toString()),
                """
                        {
                          "group" : "org.example",
                          "name" : "foo",
                          "projectPathName" : "foo",
                          "version" : "1.0.42.Final-rebuild-00001",
                          "originalVersion" : "unspecified",
                          "children" : {
                          }
                        }""");

        final String overriddenVersion = "overridden-version";
        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                AdjustRequest.builder()
                        .buildConfigParameters(
                                Map.of(
                                        BuildConfigurationParameterKeys.ALIGNMENT_PARAMETERS,
                                        String.format(
                                                "%s %s",
                                                AdjustmentSystemPropertiesUtils.createAdjustmentSystemProperty(
                                                        AdjustmentSystemPropertiesUtils.AdjustmentSystemPropertyName.MANIPULATION_DISABLE,
                                                        "true"),
                                                AdjustmentSystemPropertiesUtils.createAdjustmentSystemProperty(
                                                        AdjustmentSystemPropertiesUtils.AdjustmentSystemPropertyName.VERSION_OVERRIDE,
                                                        overriddenVersion))))
                        .tempBuild(false)
                        .brewPullActive(true)
                        .build(),
                workdir,
                null,
                null,
                resultExtractor,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
                config.manipulatorAuth());
        VersioningState expectedVersioningState = VersioningState.builder()
                .executionRootName("foo")
                .executionRootVersion(overriddenVersion)
                .build();

        ManipulatorResult manipulatorResult = provider.obtainManipulatorResult();

        assertThat(manipulatorResult.getVersioningState()).isEqualTo(expectedVersioningState);
        assertThat(manipulatorResult.getRemovedRepositories()).isEmpty();
    }

    @Test
    void obtainManipulatorResult_gmeEnabled_versioningReadButRemovedRepositoriesEmpty()
            throws IOException {

        Path build = Path.of(workdir.toString(), "build");
        Files.createDirectory(build);
        Files.writeString(
                Path.of(
                        workdir.toString(),
                        GradleAlignmentResultFile.GME_ENABLED.getGmeAlignmentResultFile().toString()),
                """
                          {
                          "executionRoot" : {
                            "groupId" : "com.github.fge",
                            "artifactId" : "btf",
                            "version" : "1.2.0.redhat-00020",
                            "originalGAV" : "com.github.fge:btf:1.2"
                          }
                        }""");

        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.STANDARD_PERSISTENT_REQUEST,
                workdir,
                null,
                null,
                resultExtractor,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
                config.manipulatorAuth());
        VersioningState expectedVersioningState = VersioningState.builder()
                .executionRootName("com.github.fge:btf")
                .executionRootVersion("1.2.0.redhat-00020")
                .build();

        ManipulatorResult manipulatorResult = provider.obtainManipulatorResult();

        assertThat(manipulatorResult.getVersioningState()).isEqualTo(expectedVersioningState);
        assertThat(manipulatorResult.getRemovedRepositories()).isEmpty();
    }

    @Test
    void obtainManipulatorResult_gmeEnabledUserOverridesProjectVersion_overrideIsIgnored()
            throws IOException {
        // in case GME is enabled, but we use version override, it's expected to have no effect at all
        Path build = Path.of(workdir.toString(), "build");
        Files.createDirectory(build);
        Files.writeString(
                Path.of(
                        workdir.toString(),
                        GradleAlignmentResultFile.GME_ENABLED.getGmeAlignmentResultFile().toString()),
                """
                          {
                          "executionRoot" : {
                            "groupId" : "com.github.fge",
                            "artifactId" : "btf",
                            "version" : "1.2.0.redhat-00020",
                            "originalGAV" : "com.github.fge:btf:1.2"
                          }
                        }""");

        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                AdjustRequest.builder()
                        .buildConfigParameters(
                                Map.of(
                                        BuildConfigurationParameterKeys.ALIGNMENT_PARAMETERS,
                                        AdjustmentSystemPropertiesUtils.createAdjustmentSystemProperty(
                                                AdjustmentSystemPropertiesUtils.AdjustmentSystemPropertyName.VERSION_OVERRIDE,
                                                "overridden-version")))
                        .tempBuild(false)
                        .brewPullActive(true)
                        .build(),
                workdir,
                null,
                null,
                resultExtractor,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
                config.manipulatorAuth());
        VersioningState expectedVersioningState = VersioningState.builder()
                .executionRootName("com.github.fge:btf")
                .executionRootVersion("1.2.0.redhat-00020")
                .build();

        ManipulatorResult manipulatorResult = provider.obtainManipulatorResult();

        assertThat(manipulatorResult.getVersioningState()).isEqualTo(expectedVersioningState);
        assertThat(manipulatorResult.getRemovedRepositories()).isEmpty();
    }

    @Test
    void obtainManipulatorResult_gmeEnabledAlignmentResultAtNonStandardLocation_alignmentResultsFileFound()
            throws IOException {

        Path target = Path.of(workdir.toString(), "target");
        Files.createDirectory(target);
        Files.writeString(
                target.resolve(GradleAlignmentResultFile.Constants.ALIGNMENT_REPORT_JSON),
                """
                          {
                          "executionRoot" : {
                            "groupId" : "com.github.fge",
                            "artifactId" : "btf",
                            "version" : "1.2.0.redhat-00020",
                            "originalGAV" : "com.github.fge:btf:1.2"
                          }
                        }""");

        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.STANDARD_PERSISTENT_REQUEST,
                workdir,
                null,
                null,
                resultExtractor,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
                config.manipulatorAuth());
        VersioningState expectedVersioningState = VersioningState.builder()
                .executionRootName("com.github.fge:btf")
                .executionRootVersion("1.2.0.redhat-00020")
                .build();

        ManipulatorResult manipulatorResult = provider.obtainManipulatorResult();

        assertThat(manipulatorResult.getVersioningState()).isEqualTo(expectedVersioningState);
        assertThat(manipulatorResult.getRemovedRepositories()).isEmpty();
    }

    @Test
    void obtainManipulatorResult_gmeEnabledAlignmentResultNotFound_resourceNotFoundThrown()
            throws IOException {

        Path weirdBuildDir = Path.of(workdir.toString(), "foo", "bar", "baz");
        Files.createDirectories(weirdBuildDir);
        Files.writeString(
                weirdBuildDir.resolve(GradleAlignmentResultFile.Constants.ALIGNMENT_REPORT_JSON),
                """
                          {
                          "executionRoot" : {
                            "groupId" : "com.github.fge",
                            "artifactId" : "btf",
                            "version" : "1.2.0.redhat-00020",
                            "originalGAV" : "com.github.fge:btf:1.2"
                          }
                        }""");

        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.STANDARD_PERSISTENT_REQUEST,
                workdir,
                null,
                null,
                resultExtractor,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
                config.manipulatorAuth());

        assertThatThrownBy(provider::obtainManipulatorResult).isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("No file with alignment results found");
    }

    @Test
    void obtainManipulatorResult_gmeDisabledUserProvidedBothVersioningAndRemovedRepositoriesFiles_bothFilesRead()
            throws IOException {
        Files.copy(
                Path.of(adjustTestUtils.getGradleProviderResourcesLocation())
                        .resolve(GradleAlignmentResultFile.GME_DISABLED.getGmeAlignmentResultFile()),
                workdir.resolve(GradleAlignmentResultFile.GME_DISABLED.getGmeAlignmentResultFile()));
        Files.copy(
                Path.of(adjustTestUtils.getGradleProviderResourcesLocation())
                        .resolve(CommonManipulatorResultExtractor.DEFAULT_REMOVED_REPOSITORIES_FILENAME),
                workdir.resolve(CommonManipulatorResultExtractor.DEFAULT_REMOVED_REPOSITORIES_FILENAME));

        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.MANIPULATOR_DISABLED_REQUEST,
                workdir,
                null,
                null,
                resultExtractor,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
                config.manipulatorAuth());
        VersioningState expectedVersioningState = VersioningState.builder()
                .executionRootName("foo")
                .executionRootVersion("1.0.42.Final-rebuild-00001")
                .build();
        List<RemovedRepository> expectedRemovedRepositories = List.of(
                RemovedRepository.builder()
                        .id("foo")
                        .name("foo")
                        .url("https://example.com")
                        .releases(true)
                        .snapshots(true)
                        .build());

        ManipulatorResult manipulatorResult = provider.obtainManipulatorResult();

        assertThat(manipulatorResult.getVersioningState()).isEqualTo(expectedVersioningState);
        assertThat(manipulatorResult.getRemovedRepositories()).isEqualTo(expectedRemovedRepositories);
    }

    @Test
    void obtainManipulatorResult_gmeDisabledNoUserProvidedFileWithGroup_computesGroupAndName() {
        // Configure mock GradleCommands to return group and name
        when(gradleCommands.getGroup(any(Path.class))).thenReturn("org.example.test");
        when(gradleCommands.getName(any(Path.class))).thenReturn("test-project");
        when(gradleCommands.getVersion(any(Path.class))).thenReturn("1.0.0");

        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.MANIPULATOR_DISABLED_REQUEST,
                workdir,
                null,
                null,
                resultExtractor,
                TestDataFactory.userLogger,
                gradleCommands,
                scriptPrefetcher,
                config.manipulatorAuth());

        VersioningState expectedVersioningState = VersioningState.builder()
                .executionRootName("org.example.test:test-project")
                .executionRootVersion("1.0.0")
                .build();

        ManipulatorResult manipulatorResult = provider.obtainManipulatorResult();

        assertThat(manipulatorResult.getVersioningState()).isEqualTo(expectedVersioningState);
        assertThat(manipulatorResult.getRemovedRepositories()).isEmpty();
    }

    @Test
    void obtainManipulatorResult_gmeDisabledNoUserProvidedFileWithoutGroup_computesNameOnly() {
        // Configure mock GradleCommands to return empty group and name
        when(gradleCommands.getGroup(any(Path.class))).thenReturn("");
        when(gradleCommands.getName(any(Path.class))).thenReturn("test-project");
        when(gradleCommands.getVersion(any(Path.class))).thenReturn("2.0.0");

        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.MANIPULATOR_DISABLED_REQUEST,
                workdir,
                null,
                null,
                resultExtractor,
                TestDataFactory.userLogger,
                gradleCommands,
                scriptPrefetcher,
                config.manipulatorAuth());

        VersioningState expectedVersioningState = VersioningState.builder()
                .executionRootName(":test-project")
                .executionRootVersion("2.0.0")
                .build();

        ManipulatorResult manipulatorResult = provider.obtainManipulatorResult();

        assertThat(manipulatorResult.getVersioningState()).isEqualTo(expectedVersioningState);
        assertThat(manipulatorResult.getRemovedRepositories()).isEmpty();
    }

    @Test
    void obtainManipulatorResult_gmeDisabledNoUserProvidedFileWithGroupAndVersionOverride_computesGroupNameAndOverriddenVersion() {
        // Configure mock GradleCommands to return group and name
        when(gradleCommands.getGroup(any(Path.class))).thenReturn("com.example");
        when(gradleCommands.getName(any(Path.class))).thenReturn("my-project");
        when(gradleCommands.getVersion(any(Path.class))).thenReturn("1.0.0");

        final String overriddenVersion = "3.0.0-redhat-00001";
        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                AdjustRequest.builder()
                        .buildConfigParameters(
                                Map.of(
                                        BuildConfigurationParameterKeys.ALIGNMENT_PARAMETERS,
                                        String.format(
                                                "%s %s",
                                                AdjustmentSystemPropertiesUtils.createAdjustmentSystemProperty(
                                                        AdjustmentSystemPropertiesUtils.AdjustmentSystemPropertyName.MANIPULATION_DISABLE,
                                                        "true"),
                                                AdjustmentSystemPropertiesUtils.createAdjustmentSystemProperty(
                                                        AdjustmentSystemPropertiesUtils.AdjustmentSystemPropertyName.VERSION_OVERRIDE,
                                                        overriddenVersion))))
                        .tempBuild(false)
                        .brewPullActive(true)
                        .build(),
                workdir,
                null,
                null,
                resultExtractor,
                TestDataFactory.userLogger,
                gradleCommands,
                scriptPrefetcher,
                config.manipulatorAuth());

        VersioningState expectedVersioningState = VersioningState.builder()
                .executionRootName("com.example:my-project")
                .executionRootVersion(overriddenVersion)
                .build();

        ManipulatorResult manipulatorResult = provider.obtainManipulatorResult();

        assertThat(manipulatorResult.getVersioningState()).isEqualTo(expectedVersioningState);
        assertThat(manipulatorResult.getRemovedRepositories()).isEmpty();
    }

    @Test
    void computeAlignmentParametersOverrides_standardPersistentRequest_overridesCorrectly() {
        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.STANDARD_PERSISTENT_REQUEST,
                workdir,
                null,
                null,
                null,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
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
        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.STANDARD_TEMPORARY_REQUEST,
                workdir,
                null,
                null,
                null,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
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
        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.TEST_PERSISTENT_REQUEST,
                workdir,
                null,
                null,
                null,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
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
        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.TEST_TEMPORARY_REQUEST,
                workdir,
                null,
                null,
                null,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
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
    void prepareCommand_standardPersistentBuildWithPersistentPreference_generatedCommandIsCorrect() {
        AdjustRequest adjustRequest = AdjustRequest.builder()
                .ref("master")
                .callback(
                        Request.builder()
                                .method(Request.Method.POST)
                                .uri(URI.create("https://example.com/callback"))
                                .build())
                .sync(true)
                .originRepoUrl("https://github.com/project/repo")
                .buildConfigParameters(Map.of(BuildConfigurationParameterKeys.ALIGNMENT_PARAMETERS, "-Doverride=user"))
                .tempBuild(false)
                .alignmentPreference(AlignmentPreference.PREFER_PERSISTENT)
                .taskId(TASK_ID)
                .buildType(BuildType.GRADLE)
                .pncDefaultAlignmentParameters("-Doverride=default")
                .internalUrl(
                        InternalGitRepositoryUrl.builder()
                                .readwriteUrl("https://gitlab.com/test-workspace/repo/project.git")
                                .readonlyUrl("https://gitlab.com/test-workspace/repo/project.git")
                                .build())
                .build();
        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                adjustRequest,
                workdir,
                null,
                null,
                null,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
                config.manipulatorAuth());

        List<String> command = provider.getPreparedCommand();

        assertThat(command).containsSequence(
                List.of(
                        "/usr/lib/jvm/java-11-openjdk/bin/java",
                        "-jar",
                        config.alignment().gradleProviderConfig().cliJarPath().toString(),
                        "--target",
                        workdir.toString(),
                        "--init-script",
                        config.alignment().gradleProviderConfig().gradleAnalyzerPluginInitFilePath().toString(),
                        "-l",
                        config.alignment().gradleProviderConfig().defaultGradlePath().toString()));
        assertSystemPropertiesContainExactly(
                command,
                Map.ofEntries(
                        MapEntry.entry("override", 3),
                        MapEntry.entry("restMode", 1),
                        MapEntry.entry("versionIncrementalSuffix", 1),
                        MapEntry.entry("restBrewPullActive", 1),
                        MapEntry.entry("restHeaders", 1)));
        assertSystemPropertyHasValuesSortedByPriority(command, "override", List.of("default", "user", "config"));
        assertSystemPropertyHasValuesSortedByPriority(
                command,
                "restMode",
                List.of("PERSISTENT"));
        assertSystemPropertyHasValuesSortedByPriority(command, "versionIncrementalSuffix", List.of("pnc"));
        assertSystemPropertyHasValuesSortedByPriority(command, "restBrewPullActive", List.of("false"));
        assertSystemPropertyHasValuesSortedByPriority(command, "restHeaders", List.of(TEST_REST_HEADERS));
    }

    @Test
    void prepareCommand_testPersistentBuildWithTemporaryPreference_generatedCommandIsCorrect() {
        AdjustRequest adjustRequest = AdjustRequest.builder()
                .ref("master")
                .callback(
                        Request.builder()
                                .method(Request.Method.POST)
                                .uri(URI.create("https://example.com/callback"))
                                .build())
                .sync(true)
                .originRepoUrl("https://github.com/project/repo")
                .buildConfigParameters(
                        Map.of(
                                BuildConfigurationParameterKeys.ALIGNMENT_PARAMETERS,
                                "-Doverride=user -DversionIncrementalSuffix=user",
                                BuildConfigurationParameterKeys.BUILD_CATEGORY,
                                TestDataFactory.TEST_BUILD_CATEGORY))
                .tempBuild(false)
                .alignmentPreference(AlignmentPreference.PREFER_TEMPORARY)
                .taskId(TASK_ID)
                .buildType(BuildType.GRADLE)
                .pncDefaultAlignmentParameters("-Doverride=default")
                .brewPullActive(true)
                .internalUrl(
                        InternalGitRepositoryUrl.builder()
                                .readwriteUrl("https://gitlab.com/test-workspace/repo/project.git")
                                .readonlyUrl("https://gitlab.com/test-workspace/repo/project.git")
                                .build())
                .build();
        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                adjustRequest,
                workdir,
                null,
                null,
                null,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
                config.manipulatorAuth());

        List<String> command = provider.getPreparedCommand();

        assertThat(command).containsSequence(
                List.of(
                        "/usr/lib/jvm/java-11-openjdk/bin/java",
                        "-jar",
                        config.alignment().gradleProviderConfig().cliJarPath().toString(),
                        "--target",
                        workdir.toString(),
                        "--init-script",
                        config.alignment().gradleProviderConfig().gradleAnalyzerPluginInitFilePath().toString(),
                        "-l",
                        config.alignment().gradleProviderConfig().defaultGradlePath().toString()));
        assertSystemPropertiesContainExactly(
                command,
                Map.ofEntries(
                        MapEntry.entry("override", 3),
                        MapEntry.entry("restMode", 1),
                        MapEntry.entry("restBrewPullActive", 1),
                        MapEntry.entry("versionIncrementalSuffix", 2),
                        MapEntry.entry("additionalAlignmentParam", 2),
                        MapEntry.entry("restHeaders", 1)));
        assertSystemPropertyHasValuesSortedByPriority(command, "override", List.of("default", "user", "config"));
        assertSystemPropertyHasValuesSortedByPriority(command, "restMode", List.of("TEST"));
        assertSystemPropertyHasValuesSortedByPriority(command, "restBrewPullActive", List.of("true"));
        assertSystemPropertyHasValuesSortedByPriority(
                command,
                "versionIncrementalSuffix",
                List.of("user", "test-pnc"));
        assertSystemPropertyHasValuesSortedByPriority(
                command,
                "additionalAlignmentParam",
                List.of("overridable", "non-overridable"));
        assertSystemPropertyHasValuesSortedByPriority(command, "restHeaders", List.of(TEST_REST_HEADERS));
    }

    @Test
    void prepareCommand_standardBuildWithTargetOption_targetOptionAdded() throws IOException {
        Files.createDirectory(workdir.resolve("gradle-directory")); // gradle target directory checked for existence

        AdjustRequest adjustRequest = AdjustRequest.builder()
                .ref("master")
                .callback(
                        Request.builder()
                                .method(Request.Method.POST)
                                .uri(URI.create("https://example.com/callback"))
                                .build())
                .sync(true)
                .originRepoUrl("https://github.com/project/repo")
                .buildConfigParameters(
                        Map.of(
                                BuildConfigurationParameterKeys.ALIGNMENT_PARAMETERS,
                                "-Doverride=user -t=gradle-directory"))
                .tempBuild(false)
                .alignmentPreference(AlignmentPreference.PREFER_PERSISTENT)
                .taskId(TASK_ID)
                .buildType(BuildType.GRADLE)
                .pncDefaultAlignmentParameters("-Doverride=default")
                .brewPullActive(false)
                .internalUrl(
                        InternalGitRepositoryUrl.builder()
                                .readwriteUrl("https://gitlab.com/test-workspace/repo/project.git")
                                .readonlyUrl("https://gitlab.com/test-workspace/repo/project.git")
                                .build())
                .build();
        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                adjustRequest,
                workdir,
                null,
                null,
                null,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
                config.manipulatorAuth());

        List<String> command = provider.getPreparedCommand();

        assertThat(command).containsSequence(
                List.of(
                        "/usr/lib/jvm/java-11-openjdk/bin/java",
                        "-jar",
                        config.alignment().gradleProviderConfig().cliJarPath().toString(),
                        "--target",
                        workdir.resolve("gradle-directory").toString(),
                        "--init-script",
                        config.alignment().gradleProviderConfig().gradleAnalyzerPluginInitFilePath().toString(),
                        "-l",
                        config.alignment().gradleProviderConfig().defaultGradlePath().toString()));
        assertSystemPropertiesContainExactly(
                command,
                Map.ofEntries(
                        MapEntry.entry("override", 3),
                        MapEntry.entry("restMode", 1),
                        MapEntry.entry("versionIncrementalSuffix", 1),
                        MapEntry.entry("restBrewPullActive", 1),
                        MapEntry.entry("restHeaders", 1)));
        assertSystemPropertyHasValuesSortedByPriority(command, "override", List.of("default", "user", "config"));
        assertSystemPropertyHasValuesSortedByPriority(command, "restMode", List.of("PERSISTENT"));
        assertSystemPropertyHasValuesSortedByPriority(command, "versionIncrementalSuffix", List.of("pnc"));
        assertSystemPropertyHasValuesSortedByPriority(command, "restBrewPullActive", List.of("false"));
        assertSystemPropertyHasValuesSortedByPriority(command, "restHeaders", List.of(TEST_REST_HEADERS));

        Files.deleteIfExists(workdir.resolve("gradle-directory")); // gradle target directory checked for existence
    }

    @Test
    void prepareCommand_overridesPrecedence_isSortedCorrectly() {
        AdjustRequest adjustRequest = AdjustRequest.builder()
                .ref("main")
                .callback(
                        Request.builder()
                                .method(Request.Method.POST)
                                .uri(URI.create("https://example.com/callback"))
                                .build())
                .originRepoUrl("git@gitlab.com:repo/project.git")
                .buildConfigParameters(
                        Map.of(
                                BuildConfigurationParameterKeys.BUILD_CATEGORY,
                                TEST_BUILD_CATEGORY,
                                BuildConfigurationParameterKeys.ALIGNMENT_PARAMETERS,
                                "-DadditionalAlignmentParam=user"))
                .taskId(TASK_ID)
                .buildType(BuildType.GRADLE)
                .internalUrl(
                        InternalGitRepositoryUrl.builder()
                                .readwriteUrl("https://gitlab.com/test-workspace/repo/project.git")
                                .readonlyUrl("https://gitlab.com/test-workspace/repo/project.git")
                                .build())
                .build();
        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                adjustRequest,
                workdir,
                null,
                null,
                null,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
                config.manipulatorAuth());

        List<String> command = provider.getPreparedCommand();

        assertSystemPropertyHasValuesSortedByPriority(
                command,
                "additionalAlignmentParam",
                List.of("overridable", "user", "non-overridable"));
    }

    @Test
    void prepareExtraEnvs_standardRequest_containsRequiredEnvVariables() {
        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.MANIPULATOR_DISABLED_REQUEST,
                workdir,
                null,
                null,
                null,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
                config.manipulatorAuth());

        Map<String, String> envs = provider.prepareExtraEnvs();

        assertThat(envs).containsKey(EnvironmentConfig.HOME_ENV_VARIABLE);
        assertThat(envs).containsKey(EnvironmentConfig.LANG_ENV_VARIABLE);
    }

    @Test
    void prepareExtraEnvs_propagatedEnvPrefixes_configuredWithArtifactoryPrefix() {
        assertThat(coreConfig.envs().propagatedEnvPrefixes().orElse(List.of())).containsExactly("ARTIFACTORY");
    }

    @Test
    void prepareExtraEnvs_prefixMatchedEnvVars_areIncluded() {
        // Find any env var in the current process that starts with a configured prefix
        List<String> prefixes = coreConfig.envs().propagatedEnvPrefixes().orElse(List.of());
        Map<String, String> matchingEnvVars = System.getenv()
                .entrySet()
                .stream()
                .filter(e -> prefixes.stream().anyMatch(e.getKey()::startsWith))
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        GradleProvider provider = new GradleProvider(
                config.alignment(),
                coreConfig.envs(),
                TestDataFactory.MANIPULATOR_DISABLED_REQUEST,
                workdir,
                null,
                null,
                null,
                TestDataFactory.userLogger,
                null,
                scriptPrefetcher,
                config.manipulatorAuth());

        Map<String, String> envs = provider.prepareExtraEnvs();

        // All prefix-matched process env vars must be present in the result
        matchingEnvVars.forEach((key, value) -> assertThat(envs).containsEntry(key, value));
    }
}
