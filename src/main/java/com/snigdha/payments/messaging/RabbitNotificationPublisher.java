package com.snigdha.payments.messaging;

import com.snigdha.payments.events.PaymentStatusChanged;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Sends a customer notification to RabbitMQ for each payment status change. Called by the
 * outbox relay; any AMQP failure propagates so the outbox row is retried.
 * The routing key (payment.pending, payment.settled, ...) lets consumers subscribe to
 * only the statuses they care about.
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

    public void publish(PaymentStatusChanged event) {
        String routingKey = "payment." + event.status().name().toLowerCase(Locale.ROOT);
        var notification = new PaymentNotification(
                event.reference(),
                event.status().name(),
                event.amount(),
                event.currency(),
                event.creditorAccount(),
                "Payment " + event.reference() + " is now " + event.status());
        rabbitTemplate.convertAndSend(exchange, routingKey, notification);
        log.info("Queued notification {} for payment {}", routingKey, event.reference());
    }
}
