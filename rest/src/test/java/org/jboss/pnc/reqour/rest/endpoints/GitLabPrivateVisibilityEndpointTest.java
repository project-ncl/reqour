/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.rest.endpoints;

import static org.jboss.pnc.api.constants.HttpHeaders.ACCEPT_STRING;
import static org.jboss.pnc.api.constants.HttpHeaders.CONTENT_TYPE_STRING;
import static org.jboss.pnc.reqour.common.TestDataSupplier.CALLBACK_PATH;
import static org.jboss.pnc.reqour.rest.endpoints.TestConstants.TEST_USER;

import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;

import org.gitlab4j.api.GitLabApiException;
import org.gitlab4j.api.utils.UrlEncoder;
import org.jboss.pnc.api.reqour.rest.InternalSCMRepositoryCreationEndpoint;
import org.jboss.pnc.reqour.common.TestDataSupplier;
import org.jboss.pnc.reqour.common.TestUtils;
import org.jboss.pnc.reqour.common.profile.WithGitLabPrivateRepositoryVisibility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.client.WireMock;

import io.quarkiverse.wiremock.devservice.ConnectWireMock;
import io.quarkus.test.common.http.TestHTTPEndpoint;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.restassured.RestAssured;

/**
 * Verifies that when the configured repository visibility is {@code PRIVATE} (see
 * {@link WithGitLabPrivateRepositoryVisibility}), a newly created GitLab project is created as private, i.e. the
 * project
 * creation request carries {@code visibility=private}.
 */
@QuarkusTest
@TestHTTPEndpoint(InternalSCMRepositoryCreationEndpoint.class)
@TestProfile(WithGitLabPrivateRepositoryVisibility.class)
@ConnectWireMock
@TestSecurity(user = TEST_USER, roles = { OidcRoleConstants.PNC_APP_REPOUR_USER })
public class GitLabPrivateVisibilityEndpointTest {

    private static final String GITLAB_API_PATH = "/api/v4";

    @Inject
    ObjectMapper objectMapper;

    WireMock wireMock;

    @BeforeEach
    void setUp() {
        wireMock.register(WireMock.post(CALLBACK_PATH).willReturn(WireMock.ok()));
    }

    @AfterEach
    void tearDown() {
        wireMock.resetRequests();
    }

    @Test
    void createInternalSCMRepository_configuredPrivateVisibility_createsPrivateProject()
            throws InterruptedException, JsonProcessingException {
        String projectPath = TestDataSupplier.InternalSCM.WORKSPACE_NAME + "/"
                + TestDataSupplier.InternalSCM.PROJECT_NAME;
        wireMock.register(
                WireMock.get(GITLAB_API_PATH + "/projects/" + UrlEncoder.urlEncode(projectPath))
                        .willReturn(
                                WireMock.notFound()
                                        .withBody(
                                                objectMapper.writeValueAsString(
                                                        new GitLabApiException("Project not found")))
                                        .withHeader(CONTENT_TYPE_STRING, MediaType.APPLICATION_JSON)));
        // The stub only matches when the project is requested to be created as private.
        wireMock.register(
                WireMock.post(GITLAB_API_PATH + "/projects")
                        .withFormParam(
                                "namespace_id",
                                WireMock.equalTo(String.valueOf(TestDataSupplier.InternalSCM.WORKSPACE_ID)))
                        .withFormParam("name", WireMock.equalTo(TestDataSupplier.InternalSCM.PROJECT_NAME))
                        .withFormParam("visibility", WireMock.equalTo("private"))
                        .withHeader(CONTENT_TYPE_STRING, WireMock.equalTo(MediaType.APPLICATION_FORM_URLENCODED))
                        .withHeader(ACCEPT_STRING, WireMock.equalTo(MediaType.APPLICATION_JSON))
                        .willReturn(
                                WireMock.ok(
                                        objectMapper.writeValueAsString(
                                                TestDataSupplier.InternalSCM.projectFromTestWorkspace()))
                                        .withHeader(CONTENT_TYPE_STRING, MediaType.APPLICATION_JSON)));
        WireMockUtils.registerGet(
                wireMock,
                GITLAB_API_PATH + "/projects/" + TestDataSupplier.InternalSCM.PROJECT_ID
                        + "/protected_tags?page=1&per_page=100",
                objectMapper.writeValueAsString(TestDataSupplier.InternalSCM.protectedTags()));
        wireMock.register(
                WireMock.post(
                        GITLAB_API_PATH + "/projects/" + TestDataSupplier.InternalSCM.PROJECT_ID + "/protected_tags")
                        .withFormParam(
                                "name",
                                WireMock.equalTo(TestDataSupplier.InternalSCM.createdProtectedTag().getName()))
                        .withHeader(CONTENT_TYPE_STRING, WireMock.equalTo(MediaType.APPLICATION_FORM_URLENCODED))
                        .withHeader(ACCEPT_STRING, WireMock.equalTo(MediaType.APPLICATION_JSON))
                        .willReturn(
                                WireMock.ok(
                                        objectMapper
                                                .writeValueAsString(TestDataSupplier.InternalSCM.createdProtectedTag()))
                                        .withHeader(CONTENT_TYPE_STRING, MediaType.APPLICATION_JSON)));

        RestAssured.given()
                .when()
                .contentType(MediaType.APPLICATION_JSON)
                .body(
                        TestUtils.createInternalSCMRepoCreationRequest(
                                TestDataSupplier.InternalSCM.PROJECT_NAME,
                                TestDataSupplier.TASK_ID,
                                CALLBACK_PATH))
                .when()
                .post()
                .then()
                .statusCode(202);

        Thread.sleep(5_000);
        // The success callback is only sent if the (private-matching) creation stub was hit.
        WireMockUtils.verifyThatCallbackWasSent(
                wireMock,
                CALLBACK_PATH,
                objectMapper.writeValueAsString(TestUtils.newlyCreatedSuccess(projectPath, TestDataSupplier.TASK_ID)));
        // Explicitly assert the project was requested to be created as private.
        wireMock.verifyThat(
                1,
                WireMock.postRequestedFor(WireMock.urlEqualTo(GITLAB_API_PATH + "/projects"))
                        .withFormParam("visibility", WireMock.equalTo("private")));
    }
}
