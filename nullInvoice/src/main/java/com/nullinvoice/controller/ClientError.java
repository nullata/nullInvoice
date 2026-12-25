// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.controller;

import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * A request that Spring rejected because the caller got it wrong, such as a
 * missing parameter or broken JSON. Everything else is a server fault.
 */
record ClientError(HttpStatusCode status, String message) {

    static Optional<ClientError> from(Exception ex) {
        if (ex instanceof MethodArgumentTypeMismatchException mismatch) {
            return Optional.of(new ClientError(HttpStatus.BAD_REQUEST, mismatch.getName() + " is invalid"));
        }
        if (ex instanceof HttpMessageNotReadableException) {
            return Optional.of(new ClientError(HttpStatus.BAD_REQUEST, "request body is missing or malformed"));
        }
        if (ex instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            return Optional.of(new ClientError(error.getStatusCode(), error.getBody().getDetail()));
        }
        return Optional.empty();
    }
}
