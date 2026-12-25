// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.controller;

import jakarta.servlet.RequestDispatcher;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * The footer shows the version from the repo's VERSION file.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FooterVersionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void normalPage_showsTheVersion() throws Exception {
        mockMvc.perform(get("/suppliers"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(expectedVersion())));
    }

    @Test
    void errorPage_showsTheVersion() throws Exception {
        mockMvc.perform(get("/error").accept(MediaType.TEXT_HTML)
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404))
                .andExpect(view().name("error"))
                .andExpect(content().string(containsString(expectedVersion())));
    }

    private static String expectedVersion() throws Exception {
        return "<span id=\"app-version\">v" + Files.readString(Path.of("..", "VERSION")).trim() + "</span>";
    }
}
