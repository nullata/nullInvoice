// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;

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
    void openApiDocument_marksTheRequiredInvoiceFields() throws Exception {
        mockMvc.perform(get("/openapi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas.GenerateInvoiceRequest.required",
                        containsInAnyOrder("supplierId", "client", "items")))
                .andExpect(jsonPath("$.components.schemas.GenerateInvoiceItemDto.required",
                        containsInAnyOrder("description", "quantity", "unitPrice")));
    }

    @Test
    void swaggerUiEndpoint_servesTheUi() throws Exception {
        // springdoc redirects /swagger to the UI webjar. SecurityConfig requires
        // authentication for /swagger; the test profile's chain permits it. A 404
        // or a 500 here means the springdoc 3 swap lost the UI.
        MvcResult redirect = mockMvc.perform(get("/swagger"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        String target = UriComponentsBuilder
                .fromUriString(redirect.getResponse().getRedirectedUrl())
                .build()
                .getPath();
        assertThat(target).contains("swagger-ui");

        mockMvc.perform(get(target))
                .andExpect(status().isOk());
    }
}
