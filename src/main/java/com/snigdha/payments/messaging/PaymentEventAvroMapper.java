package com.snigdha.payments.messaging;

import com.snigdha.payments.events.PaymentStatusChanged;
import org.apache.avro.Conversions;
import org.apache.avro.LogicalTypes;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Converts {@link PaymentStatusChanged} into an Avro {@link GenericRecord} using the
 * schema in {@code avro/payment-event.avsc}. The Confluent serializer registers that
 * schema in Schema Registry on first send and writes only the schema id with each message.
 */
@Component
public class PaymentEventAvroMapper {

    private static final Conversions.DecimalConversion DECIMAL = new Conversions.DecimalConversion();

    private final Schema schema;

    public PaymentEventAvroMapper() {
        try (InputStream in = new ClassPathResource("avro/payment-event.avsc").getInputStream()) {
            this.schema = new Schema.Parser().parse(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load Avro schema", e);
        }
    }

    public Schema schema() {
        return schema;
    }

    public GenericRecord toRecord(PaymentStatusChanged e) {
        Schema amountSchema = schema.getField("amount").schema();
        LogicalTypes.Decimal decimalType = (LogicalTypes.Decimal) amountSchema.getLogicalType();
        BigDecimal amount = e.amount().setScale(decimalType.getScale(), RoundingMode.UNNECESSARY);

        GenericRecord r = new GenericData.Record(schema);
        r.put("reference", e.reference());
        r.put("previousStatus", e.previousStatus() == null ? null : e.previousStatus().name());
        r.put("status", e.status().name());
        r.put("amount", DECIMAL.toBytes(amount, amountSchema, decimalType));
        r.put("currency", e.currency());
        r.put("debtorAccount", e.debtorAccount());
        r.put("creditorAccount", e.creditorAccount());
        r.put("reason", e.reason());
        r.put("occurredAt", e.occurredAt().toEpochMilli());
        return r;
    }
}
