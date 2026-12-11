package com.snigdha.payments.messaging;

import com.snigdha.payments.events.PaymentStatusChanged;
import org.apache.avro.generic.GenericRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Sends payment events to Kafka as Avro records, keyed by the payment reference so all events
 * for one payment land on the same partition, in order. Called by the outbox relay; it waits
 * for the broker's acknowledgement and throws on failure so the outbox row is retried.
 */
@Component
public class KafkaPaymentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaPaymentEventPublisher.class);
    private static final long SEND_TIMEOUT_SECONDS = 10;

    private final KafkaTemplate<String, GenericRecord> kafkaTemplate;
    private final PaymentEventAvroMapper mapper;
    private final String topic;

    public KafkaPaymentEventPublisher(KafkaTemplate<String, GenericRecord> kafkaTemplate,
                                      PaymentEventAvroMapper mapper,
                                      @Value("${app.kafka.payment-events-topic}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.mapper = mapper;
        this.topic = topic;
    }

    public void publish(PaymentStatusChanged event) {
        try {
            RecordMetadata meta = kafkaTemplate.send(topic, event.reference(), mapper.toRecord(event))
                    .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .getRecordMetadata();
            log.info("Published {} for payment {} to {}-{}@{}",
                    event.status(), event.reference(), topic, meta.partition(), meta.offset());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing to Kafka", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Kafka publish failed for payment " + event.reference(), e);
        }
    }
}
