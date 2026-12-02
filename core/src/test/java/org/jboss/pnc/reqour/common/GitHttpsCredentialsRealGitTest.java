/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Runs real {@code git} against the environment {@link GitHttpsCredentials} produces, to pin down the
 * {@code GIT_CONFIG_*} semantics the HTTPS support relies on: that the authentication header is scoped to the GitLab
 * host, that both {@code insteadOf} entries survive and rewrite the legacy SSH URLs, and that the credential-helper
 * list is reset. No network access is needed — none of these commands contacts a remote.
 * <p>
 * This is the one test that would catch a future git changing those semantics, or a runtime image whose git is older
 * than 2.31 and therefore ignores {@code GIT_CONFIG_COUNT} entirely.
 */
class GitHttpsCredentialsRealGitTest {

    private static final String HOSTNAME = "gitlab.example.com";
    /** Randomly generated — not a real credential. */
    private static final String TOKEN = "glpat-ZZiUV8G4ehK6hcQJnGmlXkvp8TzE"; // HashiCorpIgnore
    private static final String EXPECTED_HEADER = "Authorization: Basic "
            + Base64.getEncoder().encodeToString(("oauth2:" + TOKEN).getBytes(StandardCharsets.UTF_8));

    private static final Map<String, String> CREDENTIALS_ENV = GitHttpsCredentials
            .buildEnv(HOSTNAME, TOKEN, Map.of());

    private static String git;
    private static String gitVersion;

    @TempDir
    Path workdir;

    @BeforeAll
    static void resolveGit() throws Exception {
        // The child environment is cleared below, so the executable cannot be found through PATH lookup
        git = findExecutable("git");
        gitVersion = run(git, List.of(git, "--version"), Map.of(), null).stdout().strip();
    }

    @Test
    void extraheader_gitLabUrl_isSentToTheGitLabHost() throws Exception {
        Result result = git("config", "--get-urlmatch", "http", "https://" + HOSTNAME + "/ws/p.git");

        assertThat(result.stdout()).as("git %s", gitVersion).contains("http.extraheader " + EXPECTED_HEADER);
    }

    @Test
    void extraheader_gitHubUrl_isNotSent() throws Exception {
        Result result = git("config", "--get-urlmatch", "http", "https://github.com/foo/bar.git");

        assertThat(result.stdout()).as("git %s: the token must never reach another host", gitVersion).isBlank();
        assertThat(result.exitCode()).isNotZero();
    }

    @Test
    void insteadOf_bothEntriesSurvive() throws Exception {
        Result result = git("config", "--get-all", "url.https://" + HOSTNAME + "/.insteadOf");

        assertThat(result.stdout().lines()).as("git %s", gitVersion)
                .containsExactly("git@" + HOSTNAME + ":", "ssh://git@" + HOSTNAME + "/");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                    // legacy scp-like internal URL -> rewritten to HTTPS
                    "git@gitlab.example.com:ws/p.git        | https://gitlab.example.com/ws/p.git",
                    // legacy ssh:// internal URL -> rewritten to HTTPS
                    "ssh://git@gitlab.example.com/ws/p.git  | https://gitlab.example.com/ws/p.git",
                    // already HTTPS -> untouched
                    "https://gitlab.example.com/ws/p.git    | https://gitlab.example.com/ws/p.git",
                    // other hosts -> untouched, GitHub deployments and upstream clones are unaffected
                    "https://github.com/foo/bar.git         | https://github.com/foo/bar.git",
                    "git@github.com:foo/bar.git             | git@github.com:foo/bar.git",
                    "file:///tmp/some-repo                  | file:///tmp/some-repo" })
    void insteadOf_rewritesOnlyTheConfiguredGitLabHost(String url, String expectedUrl) throws Exception {
        Result result = git("ls-remote", "--get-url", url);

        assertThat(result.stdout().strip()).as("git %s", gitVersion).isEqualTo(expectedUrl);
    }

    @Test
    void credentialHelper_isNotConsulted() throws Exception {
        Path fakeHome = Files.createDirectory(workdir.resolve("home"));
        // A helper configured outside our environment, standing in for one in the image's system git config. It
        // hands out credentials, so if it is ever consulted the test sees them.
        Files.writeString(
                fakeHome.resolve(".gitconfig"),
                "[credential]\n\thelper = \"!f() { echo username=leaked; echo password=leaked; }; f\"\n");
        Map<String, String> home = Map.of("HOME", fakeHome.toString());
        String request = "protocol=https\nhost=" + HOSTNAME + "\n\n";

        Result withoutCredentialsEnv = run(git, gitCommand("credential", "fill"), home, request);
        Result withCredentialsEnv = run(git, gitCommand("credential", "fill"), merged(home), request);

        assertThat(withoutCredentialsEnv.stdout()).as("control: the helper must be reachable to begin with")
                .contains("password=leaked");
        assertThat(withCredentialsEnv.stdout()).as("git %s", gitVersion).doesNotContain("leaked");
        // GIT_TERMINAL_PROMPT=0 then makes it fail fast rather than block on a prompt
        assertThat(withCredentialsEnv.exitCode()).isNotZero();
    }

    private Result git(String... args) throws IOException, InterruptedException {
        return run(git, gitCommand(args), merged(Map.of()), null);
    }

    private static List<String> gitCommand(String... args) {
        List<String> command = new ArrayList<>();
        command.add(git);
        command.addAll(List.of(args));
        return command;
    }

    /** The credentials environment plus the given extras, as a git subprocess would see it. */
    private static Map<String, String> merged(Map<String, String> extras) {
        Map<String, String> env = new LinkedHashMap<>(CREDENTIALS_ENV);
        env.putAll(extras);
        return env;
    }

    private static Result run(String executable, List<String> command, Map<String, String> env, String stdin)
            throws IOException, InterruptedException {
        ProcessBuilder processBuilder = new ProcessBuilder(command);
        Map<String, String> childEnv = processBuilder.environment();
        // Mirror ProcessExecutorImpl, which replaces rather than extends the inherited environment
        childEnv.clear();
        childEnv.putAll(env);
        // Test-only: keep the machine's /etc/gitconfig from influencing the result. Production does not set this;
        // there the system config is neutralised by the credential.helper reset instead.
        childEnv.put("GIT_CONFIG_NOSYSTEM", "1");

        Process process = processBuilder.start();
        if (stdin != null) {
            try (var out = process.getOutputStream()) {
                out.write(stdin.getBytes(StandardCharsets.UTF_8));
            }
        } else {
            process.getOutputStream().close();
        }
        String stdout = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        String stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
        int exitCode = process.waitFor();
        return new Result(exitCode, stdout, stderr);
    }

    private static String findExecutable(String name) {
        String path = System.getenv("PATH");
        if (path != null) {
            for (String dir : path.split(java.io.File.pathSeparator)) {
                Path candidate = Path.of(dir, name);
                if (Files.isExecutable(candidate)) {
                    return candidate.toString();
                }
            }
        }
        throw new IllegalStateException("'" + name + "' not found on PATH, it is required by this test");
    }

    private record Result(int exitCode, String stdout, String stderr) {
    }
}
