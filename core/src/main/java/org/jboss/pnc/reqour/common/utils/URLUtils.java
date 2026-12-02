/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.common.utils;

import org.jboss.pnc.api.reqour.dto.validation.GitRepositoryURLValidator;
import org.jboss.pnc.api.reqour.dto.validation.Patterns;

public class URLUtils {

    public static GitRepositoryURLValidator.ParsedURL parseURL(String url) {
        return GitRepositoryURLValidator.parseURL(url);
    }

    /**
     * Puts the SSH user into a non-scp-like SSH URL, e.g. {@code ssh://host/org/repo.git} becomes
     * {@code ssh://user@host/org/repo.git}.
     * <p>
     * The URL is returned unchanged when it is scp-like (which already carries a user), when it already has a user,
     * or when it is an {@code http}/{@code https} URL: those authenticate with a header (see
     * {@code GitHttpsCredentials}), so a username would only end up in {@code .git/config} and in git's output for no
     * benefit.
     *
     * @param url the URL to adjust
     * @param username the SSH user to add
     * @return the URL with the user added, or the URL unchanged
     */
    public static String addUsernameToUrl(String url, String username) {
        if (username == null || !isNonScpLike(url)) {
            return url;
        }

        GitRepositoryURLValidator.ParsedURL parsedURL = parseURL(url);

        if (parsedURL == null || parsedURL.getUser() != null || isHttpBased(parsedURL.getProtocol())) {
            return url;
        }

        return composeURL(
                GitRepositoryURLValidator.ParsedURL.builder()
                        .protocol(parsedURL.getProtocol())
                        .user(username)
                        .host(parsedURL.getHost())
                        .port(parsedURL.getPort())
                        .organization(parsedURL.getOrganization())
                        .repository(parsedURL.getRepository())
                        .build());
    }

    private static boolean isHttpBased(String protocol) {
        return "http".equalsIgnoreCase(protocol) || "https".equalsIgnoreCase(protocol);
    }

    private static boolean isNonScpLike(String url) {
        return Patterns.NonScpLike.PATTERN.matcher(url).matches();
    }

    private static String composeURL(GitRepositoryURLValidator.ParsedURL parsedURL) {
        StringBuilder sb = new StringBuilder();

        if (parsedURL.getProtocol() != null) {
            sb.append(parsedURL.getProtocol()).append("://");
        }

        if (parsedURL.getUser() != null) {
            sb.append(parsedURL.getUser()).append("@");
        }

        if (parsedURL.getHost() != null) {
            sb.append(parsedURL.getHost());
        }

        if (parsedURL.getPort() != -1) {
            sb.append(":").append(parsedURL.getPort());
        }

        if (parsedURL.getOrganization() != null) {
            sb.append("/").append(parsedURL.getOrganization());
        }

        sb.append("/").append(parsedURL.getRepository());

        return sb.toString();
    }
}
