// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.controller;

import com.nullinvoice.service.AuthenticationService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * API errors are always JSON, and mistakes by the caller are 4xx. Runs a real
 * server with the real SecurityConfig, because some of these errors only reach
 * the /error page of a real server.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:nullinvoice_api_errors;MODE=MariaDB;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "nullinvoice.queue.enabled=false"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ApiErrorResponseTest {

    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @Autowired
    private AuthenticationService authenticationService;

    private String apiKey;

    @BeforeAll
    void createLogin() {
        // without an admin, the app redirects to /setup
        authenticationService.createInitialAdmin("admin", "test-password", null);
        apiKey = authenticationService.generateApiKey("test").getApiKey();
    }

    @ParameterizedTest(name = "{0} {1} ({2}, accepts {3}) is {5}")
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "GET    | /api/v1/invoices/NOPE                   | -                | */*             | -      | 404 | invoice not found: NOPE",
        "GET    | /api/v1/invoices/NOPE                   | -                | text/html       | -      | 404 | invoice not found: NOPE",
        "GET    | /api/v1/invoices/NOPE/pdf               | -                | application/pdf | -      | 404 | invoice not found: NOPE",
        "GET    | /api/v1/invoices?status=bogus           | -                | */*             | -      | 400 | invalid status: bogus",
        "GET    | /api/v1/invoices/NOPE?supplierId=abc    | -                | */*             | -      | 400 | supplierId is invalid",
        "GET    | /api/v1/invoice-requests/abc            | -                | */*             | -      | 400 | requestId is invalid",
        "GET    | /api/v1/invoices/export/preview         | -                | */*             | -      | 400 | supplierId",
        "POST   | /api/v1/invoices/generate               | application/json | */*             | {}     | 400 | supplierId is required",
        "POST   | /api/v1/invoices/generate               | application/json | */*             | {oops  | 400 | request body is missing or malformed",
        "POST   | /api/v1/invoices/generate               | text/plain       | */*             | x      | 415 | text/plain",
        "DELETE | /api/v1/invoices/NOPE                   | -                | */*             | -      | 405 | DELETE",
        "GET    | /api/v1/nope                            | -                | */*             | -      | 404 | endpoint not found",
        "GET    | /api/v1/nope                            | -                | text/html       | -      | 404 | endpoint not found",
        "POST   | /api/v1/nope                            | application/json | */*             | {}     | 404 | endpoint not found"
    })
    void errorIsJsonWithTheRightStatus(String method, String path, String contentType, String accept, String body,
            int expectedStatus, String expectedMessage) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Authorization", "Bearer " + apiKey)
                .header("Accept", accept)
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (contentType != null) {
            request.header("Content-Type", contentType);
        }

        HttpResponse<String> response = CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).as(response.body()).isEqualTo(expectedStatus);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("application/json");
        assertThat(response.body()).startsWith("{\"error\":\"").contains(expectedMessage);
    }
}
