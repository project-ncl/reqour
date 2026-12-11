/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.common.profile;

import java.util.Map;

import org.jboss.pnc.reqour.config.ConfigConstants;

/**
 * Keeps GitLab as the enabled provider (as in the default test configuration), but overrides the visibility of newly
 * created internal repositories to {@code PRIVATE} (the default is {@code PUBLIC}).
 */
public class WithGitLabPrivateRepositoryVisibility extends CommonTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of(ConfigConstants.GIT_PROVIDERS + ".gitlab.visibility", "PRIVATE");
    }
}
