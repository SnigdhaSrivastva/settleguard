package com.snigdha.payments.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Stands in for an email/SMS service. Failures are retried (see spring.rabbitmq.listener
 * settings); a message that still fails is rejected and routed to the dead-letter queue
 * for an operator to inspect instead of being lost or retried forever.
 */
@Component
public class NotificationConsumer {

    private static final Logger log = LoggerFactory.getLogger(NotificationConsumer.class);

    @RabbitListener(queues = "${app.rabbit.notification-queue}")
    public void handle(PaymentNotification notification) {
        if (notification.creditorAccount() == null || notification.creditorAccount().isBlank()) {
            throw new AmqpRejectAndDontRequeueException("No recipient for payment " + notification.reference());
        }
        log.info("Notify holder of {}: {}", notification.creditorAccount(), notification.message());
    }
}
