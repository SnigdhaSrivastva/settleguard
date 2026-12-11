package com.snigdha.payments.service;

/** The requested status change is not allowed from the current status (HTTP 409). */
public class InvalidPaymentStateException extends RuntimeException {
    public InvalidPaymentStateException(String message) {
        super(message);
    }
}
