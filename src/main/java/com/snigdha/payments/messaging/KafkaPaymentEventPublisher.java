package com.snigdha.payments.messaging;

import com.snigdha.payments.events.PaymentStatusChanged;
import org.apache.avro.generic.GenericRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Publishes every payment status change to Kafka as an Avro record, keyed by the payment
 * reference so all events for one payment land on the same partition, in order.
 */
@Component
public class KafkaPaymentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaPaymentEventPublisher.class);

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

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(PaymentStatusChanged event) {
        kafkaTemplate.send(topic, event.reference(), mapper.toRecord(event))
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Kafka publish failed for payment {} ({})", event.reference(), event.status(), ex);
                    } else {
                        log.info("Published {} for payment {} to {}-{}@{}", event.status(), event.reference(),
                                topic, result.getRecordMetadata().partition(), result.getRecordMetadata().offset());
                    }
                });
    }
}
