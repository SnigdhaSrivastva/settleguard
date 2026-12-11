package com.snigdha.payments.service;

/** The idempotency key was already used for a different payment (HTTP 409). */
public class IdempotencyConflictException extends RuntimeException {
    public IdempotencyConflictException(String idempotencyKey) {
        super("Idempotency-Key " + idempotencyKey + " was already used with different payment details");
    }
}
