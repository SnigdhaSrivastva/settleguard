package com.snigdha.payments.messaging;

import com.snigdha.payments.events.PaymentStatusChanged;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Locale;

/**
 * Sends a customer notification to RabbitMQ after each committed status change.
 * The routing key (payment.pending, payment.settled, ...) lets consumers subscribe
 * to only the statuses they care about.
 */
@Component
public class RabbitNotificationPublisher {

    private static final Logger log = LoggerFactory.getLogger(RabbitNotificationPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String exchange;

    public RabbitNotificationPublisher(RabbitTemplate rabbitTemplate,
                                       @Value("${app.rabbit.exchange}") String exchange) {
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(PaymentStatusChanged event) {
        String routingKey = "payment." + event.status().name().toLowerCase(Locale.ROOT);
        var notification = new PaymentNotification(
                event.reference(),
                event.status().name(),
                event.amount(),
                event.currency(),
                event.creditorAccount(),
                "Payment " + event.reference() + " is now " + event.status());
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, notification);
            log.info("Queued notification {} for payment {}", routingKey, event.reference());
        } catch (AmqpException e) {
            // The payment itself is already committed; a missed notification must not fail the API call
            log.error("RabbitMQ publish failed for payment {}", event.reference(), e);
        }
    }
}
