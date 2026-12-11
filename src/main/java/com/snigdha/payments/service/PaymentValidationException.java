package com.snigdha.payments.service;

/** The request breaks a business rule (HTTP 422). */
public class PaymentValidationException extends RuntimeException {
    public PaymentValidationException(String message) {
        super(message);
    }
}
