package com.snigdha.payments.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.snigdha.payments.events.PaymentStatusChanged;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Turns each {@link PaymentStatusChanged} into outbox rows. A plain (synchronous)
 * {@code @EventListener} runs inside the caller's transaction, so the rows commit or roll
 * back together with the payment itself.
 */
@Component
public class OutboxWriter {

    static final String EVENT_TYPE = "PaymentStatusChanged";

    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;

    public OutboxWriter(OutboxEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @EventListener
    public void on(PaymentStatusChanged event) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            // Fails the surrounding transaction: better no payment than a payment with no events
            throw new IllegalStateException("Cannot serialize event for payment " + event.reference(), e);
        }
        for (OutboxEvent.Destination destination : OutboxEvent.Destination.values()) {
            repository.save(new OutboxEvent(event.reference(), destination, EVENT_TYPE, payload));
        }
    }
}
