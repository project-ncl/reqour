/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.model;

import lombok.Value;

/**
 * Representation of a project as its organization and the repository inside this organization.
 *
 * <ul>
 * <li><b>organization</b>: (sub)group, in which a repository is located,
 * e.g. {@code pnc-workspace}, or {@code pnc-workspace/lightwell-builds}
 * <li><b>repository</b>: specific repository inside the organization,
 * e.g. {@code my-repository.git}
 * </ul>
 */
@Value
public class Project {

    String organization;
    String repository;
}
