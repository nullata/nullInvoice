// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Checks the real SecurityConfig. The "test" profile replaces it with
 * TestSecurityConfig, so this class doesn't use that profile and sets up its own
 * in-memory database instead.
 */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:nullinvoice_security;MODE=MariaDB;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "nullinvoice.queue.enabled=false"
})
@AutoConfigureMockMvc
class ApiSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthCheck_needsNoApiKey() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
    }

    @Test
    void otherApiEndpoints_stillNeedAnApiKey() throws Exception {
        for (String path : new String[]{"/api/v1/invoices", "/api/v1/parties/suppliers",
            "/api/v1/invoice-requests/1", "/api/v1/health/other"}) {
            mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/v1/invoices/generate")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/health")).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongApiKey_isRejected() throws Exception {
        mockMvc.perform(get("/api/v1/invoices").header("Authorization", "Bearer wrong"))
                .andExpect(status().isUnauthorized());
    }
}
