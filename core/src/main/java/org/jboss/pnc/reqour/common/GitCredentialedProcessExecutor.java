/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.common;

import java.util.LinkedHashMap;
import java.util.Map;

import org.jboss.pnc.reqour.common.executor.process.ProcessExecutor;
import org.jboss.pnc.reqour.model.ProcessContext;

/**
 * {@link ProcessExecutor} delegate which merges {@link GitHttpsCredentials#env()} into the environment of every
 * process it runs. {@link GitCommands} wraps its executor in this once, so no git call site can miss the credentials,
 * and the environment does not have to be added by hand (and remembered) at each of them.
 */
class GitCredentialedProcessExecutor implements ProcessExecutor {

    private final ProcessExecutor delegate;
    private final GitHttpsCredentials credentials;

    GitCredentialedProcessExecutor(ProcessExecutor delegate, GitHttpsCredentials credentials) {
        this.delegate = delegate;
        this.credentials = credentials;
    }

    @Override
    public int execute(ProcessContext processContext) {
        return delegate.execute(
                processContext.toBuilder()
                        .extraEnvVariables(merge(processContext.getExtraEnvVariables()))
                        .build());
    }

    @Override
    public String stdout(ProcessContext.Builder processContextBuilder) {
        ProcessContext context = processContextBuilder.build();
        Map<String, String> merged = merge(context.getExtraEnvVariables());
        return delegate.stdout(context.toBuilder().extraEnvVariables(merged));
    }

    private Map<String, String> merge(Map<String, String> extraEnvVariables) {
        Map<String, String> credentialsEnv = credentials.env();
        if (credentialsEnv.isEmpty()) {
            return extraEnvVariables;
        }

        Map<String, String> merged = new LinkedHashMap<>();
        if (extraEnvVariables != null) {
            merged.putAll(extraEnvVariables);
        }
        merged.putAll(credentialsEnv);
        return merged;
    }
}
