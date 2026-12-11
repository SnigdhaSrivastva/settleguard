package com.snigdha.payments.messaging;

import com.snigdha.payments.domain.PaymentStatus;
import com.snigdha.payments.events.PaymentStatusChanged;
import org.apache.avro.Conversions;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentEventAvroMapperTest {

    private final PaymentEventAvroMapper mapper = new PaymentEventAvroMapper();

    @Test
    void mapsEventToValidAvroRecordWithExactDecimalAmount() {
        Instant now = Instant.parse("2026-12-11T15:00:00Z");
        var event = new PaymentStatusChanged("ref-1", PaymentStatus.PENDING, PaymentStatus.AUTHORIZED,
                new BigDecimal("1234.56"), "USD", "ACC1001", "ACC2002", "Authorized by bob", now);

        GenericRecord record = mapper.toRecord(event);

        assertThat(GenericData.get().validate(mapper.schema(), record)).isTrue();
        assertThat(record.get("status")).isEqualTo("AUTHORIZED");
        assertThat(record.get("previousStatus")).isEqualTo("PENDING");
        assertThat(record.get("occurredAt")).isEqualTo(now.toEpochMilli());

        Schema amountSchema = mapper.schema().getField("amount").schema();
        BigDecimal amount = new Conversions.DecimalConversion()
                .fromBytes((ByteBuffer) record.get("amount"), amountSchema, amountSchema.getLogicalType());
        assertThat(amount).isEqualByComparingTo("1234.56");
    }

    @Test
    void newPaymentHasNoPreviousStatus() {
        var event = new PaymentStatusChanged("ref-2", null, PaymentStatus.PENDING,
                new BigDecimal("10"), "EUR", "ACC1", "ACC2", null, Instant.now());

        GenericRecord record = mapper.toRecord(event);

        assertThat(record.get("previousStatus")).isNull();
        assertThat(GenericData.get().validate(mapper.schema(), record)).isTrue();
    }
}
