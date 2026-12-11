package com.snigdha.payments.service;

/** Maker-checker rule: a user may not approve a payment they created (HTTP 403). */
public class SegregationOfDutiesException extends RuntimeException {
    public SegregationOfDutiesException(String reference, String user) {
        super("User " + user + " created payment " + reference + " and cannot also authorize it");
    }
}
