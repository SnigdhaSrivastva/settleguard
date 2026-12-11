package com.snigdha.payments.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.snigdha.payments.events.PaymentStatusChanged;
import com.snigdha.payments.messaging.KafkaPaymentEventPublisher;
import com.snigdha.payments.messaging.RabbitNotificationPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Publishes ONE outbox row in its own transaction and records the outcome on the row.
 * Kept separate from {@link OutboxRelay} so the {@code @Transactional} proxy applies.
 */
@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;
    private final KafkaPaymentEventPublisher kafka;
    private final RabbitNotificationPublisher rabbit;

    public OutboxPublisher(OutboxEventRepository repository, ObjectMapper objectMapper,
                           KafkaPaymentEventPublisher kafka, RabbitNotificationPublisher rabbit) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.kafka = kafka;
        this.rabbit = rabbit;
    }

    /** @return true if the message was published */
    @Transactional
    public boolean publish(Long outboxId) {
        OutboxEvent row = repository.findById(outboxId).orElse(null);
        if (row == null || row.getPublishedAt() != null) {
            return true; // already handled
        }
        try {
            PaymentStatusChanged event = objectMapper.readValue(row.getPayload(), PaymentStatusChanged.class);
            switch (row.getDestination()) {
                case KAFKA -> kafka.publish(event);
                case RABBITMQ -> rabbit.publish(event);
            }
            row.markPublished();
            return true;
        } catch (Exception e) {
            row.markFailed(e.getClass().getSimpleName() + ": " + e.getMessage());
            log.warn("Outbox row {} to {} failed (attempt {}): {}",
                    row.getId(), row.getDestination(), row.getAttempts(), e.getMessage());
            return false;
        } finally {
            repository.save(row);
        }
    }
}
