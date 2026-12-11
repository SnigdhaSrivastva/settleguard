package com.snigdha.payments.service;

import com.snigdha.payments.domain.Payment;
import com.snigdha.payments.domain.PaymentStatus;
import com.snigdha.payments.events.PaymentStatusChanged;
import com.snigdha.payments.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    PaymentRepository repository;

    @Mock
    ApplicationEventPublisher events;

    PaymentService service;

    final NewPaymentCommand command =
            new NewPaymentCommand("ACC1001", "ACC2002", new BigDecimal("250.00"), "USD");

    @BeforeEach
    void setUp() {
        service = new PaymentService(repository, events);
        lenient().when(repository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void initiateCreatesPendingPaymentAndPublishesEvent() {
        when(repository.findByIdempotencyKey("key-1")).thenReturn(Optional.empty());

        Payment payment = service.initiate(command, "key-1", "alice");

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(payment.getCreatedBy()).isEqualTo("alice");
        ArgumentCaptor<PaymentStatusChanged> event = ArgumentCaptor.forClass(PaymentStatusChanged.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().previousStatus()).isNull();
        assertThat(event.getValue().status()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void sameIdempotencyKeyAndDetailsReturnsOriginalPayment() {
        Payment original = Payment.initiate("key-1", "ACC1001", "ACC2002", new BigDecimal("250.0"), "USD", "alice");
        when(repository.findByIdempotencyKey("key-1")).thenReturn(Optional.of(original));

        Payment result = service.initiate(command, "key-1", "alice");

        assertThat(result).isSameAs(original);
        verify(repository, never()).save(any());
        verify(events, never()).publishEvent(any());
    }

    @Test
    void sameIdempotencyKeyWithDifferentDetailsIsAConflict() {
        Payment original = Payment.initiate("key-1", "ACC1001", "ACC2002", new BigDecimal("999.00"), "USD", "alice");
        when(repository.findByIdempotencyKey("key-1")).thenReturn(Optional.of(original));

        assertThatThrownBy(() -> service.initiate(command, "key-1", "alice"))
                .isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void rejectsSameDebtorAndCreditor() {
        var bad = new NewPaymentCommand("ACC1001", "acc1001", new BigDecimal("10.00"), "USD");
        assertThatThrownBy(() -> service.initiate(bad, "key-2", "alice"))
                .isInstanceOf(PaymentValidationException.class)
                .hasMessageContaining("must differ");
    }

    @Test
    void rejectsMoreThanTwoDecimalPlacesAndUnsupportedCurrency() {
        var tooPrecise = new NewPaymentCommand("ACC1001", "ACC2002", new BigDecimal("10.001"), "USD");
        assertThatThrownBy(() -> service.initiate(tooPrecise, "key-3", "alice"))
                .isInstanceOf(PaymentValidationException.class);

        var badCurrency = new NewPaymentCommand("ACC1001", "ACC2002", new BigDecimal("10.00"), "JPY");
        assertThatThrownBy(() -> service.initiate(badCurrency, "key-4", "alice"))
                .isInstanceOf(PaymentValidationException.class)
                .hasMessageContaining("JPY");
    }

    @Test
    void creatorCannotAuthorizeOwnPayment() {
        Payment p = Payment.initiate("key-1", "ACC1001", "ACC2002", new BigDecimal("250.00"), "USD", "alice");
        when(repository.findByReference(p.getReference())).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.authorize(p.getReference(), "alice"))
                .isInstanceOf(SegregationOfDutiesException.class);
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void fullLifecycleAuthorizeThenSettle() {
        Payment p = Payment.initiate("key-1", "ACC1001", "ACC2002", new BigDecimal("250.00"), "USD", "alice");
        when(repository.findByReference(p.getReference())).thenReturn(Optional.of(p));

        service.authorize(p.getReference(), "bob");
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.AUTHORIZED);

        service.settle(p.getReference(), "bob");
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.SETTLED);
    }

    @Test
    void cannotSettleAPendingPayment() {
        Payment p = Payment.initiate("key-1", "ACC1001", "ACC2002", new BigDecimal("250.00"), "USD", "alice");
        when(repository.findByReference(p.getReference())).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.settle(p.getReference(), "bob"))
                .isInstanceOf(InvalidPaymentStateException.class)
                .hasMessageContaining("PENDING to SETTLED");
    }

    @Test
    void unknownReferenceIsNotFound() {
        when(repository.findByReference("nope")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get("nope")).isInstanceOf(PaymentNotFoundException.class);
    }
}
