// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.controller;

import java.util.List;
import java.util.stream.Stream;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import org.springframework.web.method.ControllerAdviceBean;

/**
 * UI pages show the styled error page, and UI endpoints that scripts call
 * return JSON errors.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UiErrorResponseTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext context;

    @ParameterizedTest
    @CsvSource({
        "/invoices/NOPE, 404",
        "/clients/abc, 400",
        "/suppliers/abc, 400",
        "/templates/abc, 400"
    })
    void pageError_showsTheErrorPage(String path, int expectedStatus) throws Exception {
        mockMvc.perform(get(path).accept(MediaType.TEXT_HTML))
                .andExpect(status().is(expectedStatus))
                .andExpect(view().name("error"))
                .andExpect(model().attribute("statusCode", expectedStatus))
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML));
    }

    @Test
    void formError_showsTheErrorPage() throws Exception {
        mockMvc.perform(post("/invoices/NOPE/mark-issued").param("supplierId", "1").param("comment", "x".repeat(501)))
                .andExpect(status().isBadRequest())
                .andExpect(view().name("error"));
    }

    @ParameterizedTest
    @CsvSource({"/suppliers/abc/invoice-count", "/clients/abc/invoice-count", "/login/hint"})
    void scriptCallError_isJson(String path) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.error").isNotEmpty());
    }

    @Test
    void invoiceFormError_isJson() throws Exception {
        mockMvc.perform(post("/invoices/generate").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").isNotEmpty());
    }

    @Test
    void everyControllerHasExactlyOneErrorHandler() {
        List<ControllerAdviceBean> handlers = ControllerAdviceBean.findAnnotatedBeans(context).stream()
                .filter(advice -> Stream.of(ApiExceptionHandler.class, UiExceptionHandler.class)
                        .anyMatch(type -> type.equals(advice.getBeanType())))
                .toList();
        assertThat(handlers).hasSize(2);

        List<Class<?>> controllers = context.getBeansWithAnnotation(Controller.class).values().stream()
                .<Class<?>>map(Object::getClass)
                .filter(type -> type.getPackage().equals(UiController.class.getPackage()))
                .filter(type -> !ErrorController.class.isAssignableFrom(type))
                .toList();
        assertThat(controllers).isNotEmpty().allSatisfy(controller ->
                assertThat(handlers.stream().filter(handler -> handler.isApplicableToBeanType(controller)))
                        .as(controller.getSimpleName()).hasSize(1));
    }
}
