package com.snigdha.payments.messaging;

import org.apache.avro.generic.GenericRecord;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Example downstream consumer (a ledger service would post entries here). It reads the
 * Avro records back through the Confluent deserializer, which fetches the schema by id.
 */
@Component
public class LedgerEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(LedgerEventConsumer.class);

    @KafkaListener(topics = "${app.kafka.payment-events-topic}", groupId = "ledger-service")
    public void onPaymentEvent(ConsumerRecord<String, GenericRecord> record) {
        GenericRecord event = record.value();
        log.info("Ledger received payment {} {} -> {} (partition {}, offset {})",
                event.get("reference"), event.get("previousStatus"), event.get("status"),
                record.partition(), record.offset());
    }
}
