package com.snigdha.payments.messaging;

import java.math.BigDecimal;

/** JSON message sent over RabbitMQ to the notification service. */
public record PaymentNotification(
        String reference,
        String status,
        BigDecimal amount,
        String currency,
        String creditorAccount,
        String message) {
}
