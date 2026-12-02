/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.common.utils;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class URLUtilsTest {

    @Test
    void addUsernameToUrl_scpLike_returnsUrlUnchanged() {
        String url = "git@github.com:foo/bar.git";

        String adjustedUrl = URLUtils.addUsernameToUrl(url, "whatever");

        assertThat(adjustedUrl).isEqualTo(url);
    }

    @Test
    void addUsernameToUrl_nonScpLikeSshWithoutUser_returnsAdjustedUrl() {
        String adjustedUrl = URLUtils.addUsernameToUrl("ssh://github.com/foo/bar.git", "user");

        assertThat(adjustedUrl).isEqualTo("ssh://user@github.com/foo/bar.git");
    }

    @Test
    void addUsernameToUrl_https_returnsUrlUnchanged() {
        // HTTPS authenticates with a header, so a username in the URL would only end up in .git/config and in git's
        // output for no benefit
        String url = "https://github.com/foo/bar.git";

        String adjustedUrl = URLUtils.addUsernameToUrl(url, "user");

        assertThat(adjustedUrl).isEqualTo(url);
    }
}
