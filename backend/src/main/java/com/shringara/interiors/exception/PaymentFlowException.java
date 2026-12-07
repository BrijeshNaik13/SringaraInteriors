package com.shringara.interiors.exception;

import org.springframework.http.HttpStatusCode;
import org.springframework.web.server.ResponseStatusException;

public final class PaymentFlowException extends ResponseStatusException {
    private final String code;

    public PaymentFlowException(HttpStatusCode status, String code, String reason) {
        super(status, reason);
        this.code = code;
    }

    public String getCode() { return code; }
}
