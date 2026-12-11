/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.config;

import java.util.List;
import java.util.Optional;

import io.smallrye.config.WithConverter;
import io.smallrye.config.WithDefault;
import io.smallrye.config.WithParentName;

/**
 * General configuration for any git provider.
 */
public interface GitProviderConfig {

    boolean enabled();

    String url();

    String username();

    String hostname();

    String readOnlyTemplate();

    String readWriteTemplate();

    String gitUrlInternalTemplate();

    /** Stripped once here for every consumer (REST clients, git, SCM content). */
    @WithConverter(StrippedStringConverter.class)
    String token();

    /** Visibility applied to newly created internal SCM repositories. */
    @WithDefault("PUBLIC")
    RepositoryVisibility visibility();

    @WithParentName
    TagProtectionConfig tagProtection();

    interface TagProtectionConfig {

        Optional<String> protectedTagsPattern();

        Optional<List<String>> protectedTagsAcceptedPatterns();
    }

    /**
     * Visibility of a newly created internal SCM repository. The constants intentionally mirror the visibility levels
     * supported by both GitLab ({@code org.gitlab4j.api.models.Visibility}) and GitHub
     * ({@code org.kohsuke.github.GHRepository.Visibility}), so they can be mapped by name.
     */
    enum RepositoryVisibility {

        PUBLIC,
        PRIVATE,
        INTERNAL;
    }
}
