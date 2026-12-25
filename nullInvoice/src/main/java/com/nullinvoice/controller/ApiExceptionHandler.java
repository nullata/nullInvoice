// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.controller;

import com.nullinvoice.dto.ErrorResponse;
import com.nullinvoice.error.ClientNotFoundException;
import com.nullinvoice.error.InvoiceNotFoundException;
import com.nullinvoice.error.InvoiceRequestNotFoundException;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

// By type, not basePackageClasses: that covers the whole package, UI pages included.
@RestControllerAdvice(assignableTypes = {
    InvoiceController.class,
    InvoiceUiApiController.class,
    InvoiceRequestController.class,
    PartyApiController.class,
    HealthController.class
})
@lombok.extern.slf4j.Slf4j
public class ApiExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(this::formatFieldError)
                .collect(Collectors.joining("; "));
        return json(HttpStatus.BAD_REQUEST, message);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleBadRequest(IllegalArgumentException ex) {
        return json(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(InvoiceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleInvoiceNotFound(InvoiceNotFoundException ex) {
        return json(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(ClientNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleClientNotFound(ClientNotFoundException ex) {
        return json(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(InvoiceRequestNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleInvoiceRequestNotFound(InvoiceRequestNotFoundException ex) {
        return json(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(Exception ex) {
        return ClientError.from(ex)
                .map(error -> json(error.status(), error.message()))
                .orElseGet(() -> {
                    log.error("Unhandled exception", ex);
                    return json(HttpStatus.INTERNAL_SERVER_ERROR, "internal server error");
                });
    }

    /**
     * Sets the content type so that the error is JSON whatever the request
     * accepts, for example on the PDF endpoint.
     */
    static ResponseEntity<ErrorResponse> json(HttpStatusCode status, String message) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(new ErrorResponse(message));
    }

    private String formatFieldError(FieldError error) {
        if (error.getDefaultMessage() == null) {
            return error.getField() + " is invalid";
        }
        return error.getField() + " " + error.getDefaultMessage();
    }
}
