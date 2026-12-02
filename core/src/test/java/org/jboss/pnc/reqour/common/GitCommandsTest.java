/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import jakarta.inject.Inject;

import org.jboss.pnc.reqour.common.executor.process.ProcessExecutor;
import org.jboss.pnc.reqour.model.ProcessContext;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class GitCommandsTest {

    private static final String TEST_LFS_PREFIX = "test-lfs";
    private static final String CREDENTIALS_ENV_KEY = "GIT_CONFIG_COUNT";

    @Inject
    GitCommands gitCommands;

    @InjectMock
    ProcessExecutor processExecutor;

    @Test
    void isLfsPresent_gitattributesNotPresent_returnsFalse() throws IOException {
        Path tempDirectory = Files.createTempDirectory(TEST_LFS_PREFIX);

        assertFalse(gitCommands.isLfsPresent(ProcessContext.withWorkdirAndIgnoringOutput(tempDirectory)));

        Files.delete(tempDirectory);
    }

    @Test
    void isLfsPresent_gitattributesPresentButNoLfsConfigured_returnsFalse() throws IOException {
        Path tempDirectory = Files.createTempDirectory(TEST_LFS_PREFIX);
        Path gitAttributesFilePath = Files.createFile(tempDirectory.resolve(Path.of(GitCommands.GIT_ATTRIBUTES)));

        assertFalse(gitCommands.isLfsPresent(ProcessContext.withWorkdirAndIgnoringOutput(tempDirectory)));

        Files.delete(gitAttributesFilePath);
        Files.delete(tempDirectory);
    }

    @Test
    void isLfsPresent_gitattributesPresentAndLfsConfigured_returnsTrue() throws IOException {
        Path tempDirectory = Files.createTempDirectory(TEST_LFS_PREFIX);
        Path gitAttributesFilePath = Files.createFile(tempDirectory.resolve(Path.of(GitCommands.GIT_ATTRIBUTES)));
        Files.writeString(gitAttributesFilePath, "*.pdf filter=lfs diff=lfs merge=lfs -text");

        assertTrue(gitCommands.isLfsPresent(ProcessContext.withWorkdirAndIgnoringOutput(tempDirectory)));

        Files.delete(gitAttributesFilePath);
        Files.delete(tempDirectory);
    }

    @Test
    void executedCommand_gitLabActive_carriesTheCredentialsEnv() throws IOException {
        Path tempDirectory = Files.createTempDirectory(TEST_LFS_PREFIX);
        ArgumentCaptor<ProcessContext> captor = ArgumentCaptor.forClass(ProcessContext.class);

        gitCommands.doesShaExists("deadbeef", ProcessContext.withWorkdirAndIgnoringOutput(tempDirectory));

        Mockito.verify(processExecutor).execute(captor.capture());
        assertThat(captor.getValue().getExtraEnvVariables()).containsKey(CREDENTIALS_ENV_KEY);

        Files.delete(tempDirectory);
    }

    @Test
    void stdoutCommand_gitLabActive_carriesTheCredentialsEnv() throws IOException {
        Path tempDirectory = Files.createTempDirectory(TEST_LFS_PREFIX);
        Mockito.when(processExecutor.stdout(Mockito.any())).thenReturn("");
        ArgumentCaptor<ProcessContext.Builder> captor = ArgumentCaptor.forClass(ProcessContext.Builder.class);

        gitCommands.listTags(ProcessContext.withWorkdirAndIgnoringOutput(tempDirectory));

        Mockito.verify(processExecutor).stdout(captor.capture());
        assertThat(captor.getValue().build().getExtraEnvVariables()).containsKey(CREDENTIALS_ENV_KEY);

        Files.delete(tempDirectory);
    }

    @Test
    void executedCommand_contextWithOwnEnv_keepsItAlongsideTheCredentialsEnv() throws IOException {
        Path tempDirectory = Files.createTempDirectory(TEST_LFS_PREFIX);
        ArgumentCaptor<ProcessContext> captor = ArgumentCaptor.forClass(ProcessContext.class);

        gitCommands.doesShaExists(
                "deadbeef",
                ProcessContext.withWorkdirAndIgnoringOutput(tempDirectory).extraEnvVariables(Map.of("FOO", "bar")));

        Mockito.verify(processExecutor).execute(captor.capture());
        assertThat(captor.getValue().getExtraEnvVariables()).containsEntry("FOO", "bar")
                .containsKey(CREDENTIALS_ENV_KEY);

        Files.delete(tempDirectory);
    }
}