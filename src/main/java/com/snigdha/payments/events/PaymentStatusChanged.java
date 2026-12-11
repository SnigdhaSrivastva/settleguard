package com.snigdha.payments.events;

import com.snigdha.payments.domain.Payment;
import com.snigdha.payments.domain.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Raised inside the service transaction whenever a payment is created or changes status.
 * {@code previousStatus} is null when the payment was just created.
 */
public record PaymentStatusChanged(
        String reference,
        PaymentStatus previousStatus,
        PaymentStatus status,
        BigDecimal amount,
        String currency,
        String debtorAccount,
        String creditorAccount,
        String reason,
        Instant occurredAt) {

    public static PaymentStatusChanged from(Payment p, PaymentStatus previousStatus) {
        return new PaymentStatusChanged(
                p.getReference(),
                previousStatus,
                p.getStatus(),
                p.getAmount(),
                p.getCurrency(),
                p.getDebtorAccount(),
                p.getCreditorAccount(),
                p.getStatusReason(),
                p.getUpdatedAt());
    }
}
