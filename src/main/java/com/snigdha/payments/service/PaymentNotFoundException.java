package com.snigdha.payments.service;

/** No payment exists with the given reference (HTTP 404). */
public class PaymentNotFoundException extends RuntimeException {
    public PaymentNotFoundException(String reference) {
        super("Payment not found: " + reference);
    }
}
