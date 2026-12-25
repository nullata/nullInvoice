// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.controller;

import com.nullinvoice.error.ClientNotFoundException;
import com.nullinvoice.error.ConfigurationException;
import com.nullinvoice.error.InvoiceNotFoundException;
import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.ModelAndView;

/**
 * Shows the error page for UI pages. The few UI endpoints that return data to
 * page scripts (@ResponseBody) get the same JSON errors as the API.
 */
@ControllerAdvice(assignableTypes = {
    UiController.class,
    TemplateUiController.class,
    AuthController.class,
    AdminController.class
})
@Slf4j
public class UiExceptionHandler {

    @ExceptionHandler({InvoiceNotFoundException.class, ClientNotFoundException.class})
    public Object handleNotFound(Exception ex, HandlerMethod endpoint) {
        return error(endpoint, HttpStatus.NOT_FOUND, ex.getMessage(), false);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public Object handleBadRequest(IllegalArgumentException ex, HandlerMethod endpoint) {
        return error(endpoint, HttpStatus.BAD_REQUEST, ex.getMessage(), false);
    }

    @ExceptionHandler(ConfigurationException.class)
    public Object handleConfigurationError(ConfigurationException ex, HandlerMethod endpoint) {
        return error(endpoint, HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage(), true);
    }

    @ExceptionHandler(IllegalStateException.class)
    public Object handleIllegalState(IllegalStateException ex, HandlerMethod endpoint) {
        return error(endpoint, HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage(), false);
    }

    @ExceptionHandler(Exception.class)
    public Object handleGeneric(Exception ex, HandlerMethod endpoint) {
        return ClientError.from(ex)
                .map(error -> error(endpoint, error.status(), error.message(), false))
                .orElseGet(() -> {
                    log.error("Unhandled UI exception", ex);
                    return error(endpoint, HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred", false);
                });
    }

    private Object error(HandlerMethod endpoint, HttpStatusCode status, String message, boolean isConfigError) {
        if (endpoint.hasMethodAnnotation(ResponseBody.class)) {
            return ApiExceptionHandler.json(status, message);
        }
        ModelAndView page = new ModelAndView("error", status);
        page.addObject("statusCode", status.value());
        page.addObject("errorMessage", message);
        page.addObject("timestamp", LocalDateTime.now());
        page.addObject("isConfigError", isConfigError);
        return page;
    }
}
