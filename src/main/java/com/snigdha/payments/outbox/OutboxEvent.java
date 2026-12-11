package com.snigdha.payments.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A message waiting to be published. Rows are inserted in the SAME DB2 transaction as the
 * payment change, so a committed payment always has its messages recorded, and a rolled-back
 * payment never does. {@link OutboxRelay} publishes them afterwards.
 *
 * <p>One row per destination: if Kafka succeeds and RabbitMQ fails, only the RabbitMQ row is
 * retried, so Kafka does not receive a duplicate.</p>
 */
@Entity
@Table(name = "OUTBOX_EVENT", indexes = {
        @Index(name = "IX_OUTBOX_PENDING", columnList = "PUBLISHED_AT, ID")
})
public class OutboxEvent {

    public enum Destination { KAFKA, RABBITMQ }

    static final int MAX_ERROR_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "AGGREGATE_ID", nullable = false, length = 36)
    private String aggregateId;

    @Enumerated(EnumType.STRING)
    @Column(name = "DESTINATION", nullable = false, length = 16)
    private Destination destination;

    @Column(name = "EVENT_TYPE", nullable = false, length = 64)
    private String eventType;

    @Column(name = "PAYLOAD", nullable = false, length = 4000)
    private String payload;

    @Column(name = "CREATED_AT", nullable = false)
    private Instant createdAt;

    @Column(name = "PUBLISHED_AT")
    private Instant publishedAt;

    @Column(name = "ATTEMPTS", nullable = false)
    private int attempts;

    @Column(name = "LAST_ERROR", length = MAX_ERROR_LENGTH)
    private String lastError;

    protected OutboxEvent() {
        // for JPA
    }

    public OutboxEvent(String aggregateId, Destination destination, String eventType, String payload) {
        this.aggregateId = aggregateId;
        this.destination = destination;
        this.eventType = eventType;
        this.payload = payload;
        this.createdAt = Instant.now();
    }

    public void markPublished() {
        this.publishedAt = Instant.now();
        this.attempts++;
        this.lastError = null;
    }

    public void markFailed(String error) {
        this.attempts++;
        String message = error == null ? "unknown error" : error;
        this.lastError = message.length() > MAX_ERROR_LENGTH ? message.substring(0, MAX_ERROR_LENGTH) : message;
    }

    public Long getId() { return id; }
    public String getAggregateId() { return aggregateId; }
    public Destination getDestination() { return destination; }
    public String getEventType() { return eventType; }
    public String getPayload() { return payload; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getPublishedAt() { return publishedAt; }
    public int getAttempts() { return attempts; }
    public String getLastError() { return lastError; }
}
