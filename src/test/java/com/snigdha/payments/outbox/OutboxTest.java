package com.snigdha.payments.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.snigdha.payments.domain.PaymentStatus;
import com.snigdha.payments.events.PaymentStatusChanged;
import com.snigdha.payments.messaging.KafkaPaymentEventPublisher;
import com.snigdha.payments.messaging.RabbitNotificationPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxTest {

    @Mock
    OutboxEventRepository repository;

    @Mock
    KafkaPaymentEventPublisher kafka;

    @Mock
    RabbitNotificationPublisher rabbit;

    final ObjectMapper objectMapper = new ObjectMapper()
            .findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    final PaymentStatusChanged event = new PaymentStatusChanged("ref-1", null, PaymentStatus.PENDING,
            new BigDecimal("250.00"), "USD", "ACC1", "ACC2", null, Instant.parse("2026-12-11T15:00:00Z"));

    OutboxPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new OutboxPublisher(repository, objectMapper, kafka, rabbit);
        lenient().when(repository.save(any(OutboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void writerStoresOneRowPerDestinationWithTheEventAsJson() throws Exception {
        new OutboxWriter(repository, objectMapper).on(event);

        ArgumentCaptor<OutboxEvent> rows = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(repository, times(2)).save(rows.capture());
        assertThat(rows.getAllValues()).extracting(OutboxEvent::getDestination)
                .containsExactly(OutboxEvent.Destination.KAFKA, OutboxEvent.Destination.RABBITMQ);
        PaymentStatusChanged roundTrip =
                objectMapper.readValue(rows.getValue().getPayload(), PaymentStatusChanged.class);
        assertThat(roundTrip).isEqualTo(event);
    }

    @Test
    void successfulPublishMarksRowPublished() throws Exception {
        OutboxEvent row = row(1L, OutboxEvent.Destination.KAFKA);
        when(repository.findById(1L)).thenReturn(Optional.of(row));

        assertThat(publisher.publish(1L)).isTrue();

        verify(kafka).publish(event);
        verify(rabbit, never()).publish(any());
        assertThat(row.getPublishedAt()).isNotNull();
        assertThat(row.getAttempts()).isEqualTo(1);
    }

    @Test
    void failedPublishRecordsErrorAndLeavesRowPending() throws Exception {
        OutboxEvent row = row(2L, OutboxEvent.Destination.RABBITMQ);
        when(repository.findById(2L)).thenReturn(Optional.of(row));
        doThrow(new IllegalStateException("broker down")).when(rabbit).publish(any());

        assertThat(publisher.publish(2L)).isFalse();

        assertThat(row.getPublishedAt()).isNull();
        assertThat(row.getAttempts()).isEqualTo(1);
        assertThat(row.getLastError()).contains("broker down");
    }

    @Test
    void relayHoldsBackLaterMessagesForAPaymentAfterAFailure() throws Exception {
        OutboxEvent first = row(10L, OutboxEvent.Destination.KAFKA);
        OutboxEvent second = row(11L, OutboxEvent.Destination.KAFKA);   // same payment, same destination
        OutboxEvent other = row(12L, OutboxEvent.Destination.RABBITMQ); // same payment, other destination
        when(repository.findTop100ByPublishedAtIsNullAndAttemptsLessThanOrderByIdAsc(anyInt()))
                .thenReturn(List.of(first, second, other));

        OutboxPublisher mockPublisher = org.mockito.Mockito.mock(OutboxPublisher.class);
        when(mockPublisher.publish(10L)).thenReturn(false);
        when(mockPublisher.publish(12L)).thenReturn(true);

        new OutboxRelay(repository, mockPublisher, 10).relay();

        verify(mockPublisher).publish(10L);
        verify(mockPublisher, never()).publish(11L); // would overtake the failed message
        verify(mockPublisher).publish(12L);
    }

    private OutboxEvent row(Long id, OutboxEvent.Destination destination) throws Exception {
        OutboxEvent row = new OutboxEvent("ref-1", destination, OutboxWriter.EVENT_TYPE,
                objectMapper.writeValueAsString(event));
        ReflectionTestUtils.setField(row, "id", id);
        return row;
    }
}
