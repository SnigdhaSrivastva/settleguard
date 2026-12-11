package com.snigdha.payments.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Payment lifecycle. Each status lists the statuses it may move to, so illegal
 * transitions (for example SETTLED -> PENDING) are rejected in one place.
 */
public enum PaymentStatus {
    PENDING,
    AUTHORIZED,
    SETTLED,
    REJECTED;

    public Set<PaymentStatus> allowedNext() {
        return switch (this) {
            case PENDING -> EnumSet.of(AUTHORIZED, REJECTED);
            case AUTHORIZED -> EnumSet.of(SETTLED, REJECTED);
            case SETTLED, REJECTED -> EnumSet.noneOf(PaymentStatus.class);
        };
    }

    public boolean canMoveTo(PaymentStatus next) {
        return allowedNext().contains(next);
    }
}
