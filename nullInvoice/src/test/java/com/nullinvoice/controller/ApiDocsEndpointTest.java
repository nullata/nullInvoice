// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasKey;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Characterization test for the Boot 4 migration (issue #1): springdoc 2.x
 * cannot load on Boot 4 and must move to the 3.x line. This test only checks
 * what must stay true across that swap — the OpenAPI document is served at
 * /openapi (this app's configured api-docs path, not the /v3/api-docs
 * default) and still lists the public API endpoints.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiDocsEndpointTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void openApiDocument_isServedAtConfiguredPath_withCoreEndpoints() throws Exception {
        mockMvc.perform(get("/openapi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").isNotEmpty())
                .andExpect(jsonPath("$.paths", hasKey("/api/v1/invoices/generate")))
                .andExpect(jsonPath("$.paths", hasKey("/api/v1/invoices")))
                .andExpect(jsonPath("$.paths", hasKey("/api/v1/health")));
    }

    @Test
    void swaggerUiEndpoint_isAlive() throws Exception {
        // /swagger is permitAll in SecurityConfig; it must keep resolving —
        // springdoc answers with a redirect or the UI itself, never 404
        mockMvc.perform(get("/swagger"))
                .andExpect(result -> assertThat(result.getResponse().getStatus())
                        .as("swagger UI must stay reachable")
                        .isNotEqualTo(404));
    }
}
