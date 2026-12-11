package com.snigdha.payments.service;

import com.snigdha.payments.domain.Payment;
import com.snigdha.payments.domain.PaymentStatus;
import com.snigdha.payments.domain.RiskLevel;
import com.snigdha.payments.events.PaymentStatusChanged;
import com.snigdha.payments.fraud.FraudAssessment;
import com.snigdha.payments.fraud.FraudRiskScorer;
import com.snigdha.payments.repository.PaymentRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Set;

/**
 * Core payment use cases. Every status change raises a {@link PaymentStatusChanged} event;
 * the outbox writer stores it in the same DB2 transaction, and the outbox relay publishes it
 * to Kafka and RabbitMQ afterwards. New payments are fraud-scored before they are saved.
 */
@Service
public class PaymentService {

    static final Set<String> SUPPORTED_CURRENCIES = Set.of("USD", "EUR", "GBP", "INR");
    static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000.00");

    private final PaymentRepository repository;
    private final ApplicationEventPublisher events;
    private final FraudRiskScorer fraudScorer;

    public PaymentService(PaymentRepository repository, ApplicationEventPublisher events,
                          FraudRiskScorer fraudScorer) {
        this.repository = repository;
        this.events = events;
        this.fraudScorer = fraudScorer;
    }

    /**
     * Creates a payment. Calling again with the same idempotency key and the same details
     * returns the original payment instead of creating a duplicate (safe client retries).
     */
    @Transactional
    public Payment initiate(NewPaymentCommand command, String idempotencyKey, String user) {
        validate(command, idempotencyKey);

        var existing = repository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            Payment original = existing.get();
            if (!sameRequest(original, command)) {
                throw new IdempotencyConflictException(idempotencyKey);
            }
            return original;
        }

        FraudAssessment risk = fraudScorer.assess(command);
        Payment payment = Payment.initiate(
                idempotencyKey,
                command.debtorAccount(),
                command.creditorAccount(),
                command.amount(),
                command.currency(),
                user);
        payment.applyRiskAssessment(risk.score(), risk.level(), risk.reasonsAsText());
        payment = repository.save(payment);
        events.publishEvent(PaymentStatusChanged.from(payment, null));

        if (risk.level() == RiskLevel.HIGH) {
            // Stop it before any approver can release it; the reason codes explain why
            return transition(payment, PaymentStatus.REJECTED,
                    "Auto-rejected: fraud risk score " + risk.score() + " (" + risk.reasonsAsText() + ")");
        }
        return payment;
    }

    @Transactional
    public Payment authorize(String reference, String user) {
        Payment payment = get(reference);
        // Maker-checker: the person who created a payment may not approve it
        if (Objects.equals(payment.getCreatedBy(), user)) {
            throw new SegregationOfDutiesException(reference, user);
        }
        return transition(payment, PaymentStatus.AUTHORIZED, "Authorized by " + user);
    }

    @Transactional
    public Payment settle(String reference, String user) {
        return transition(get(reference), PaymentStatus.SETTLED, "Settled by " + user);
    }

    @Transactional
    public Payment reject(String reference, String reason, String user) {
        String why = (reason == null || reason.isBlank()) ? "Rejected by " + user : reason + " (" + user + ")";
        return transition(get(reference), PaymentStatus.REJECTED, why);
    }

    @Transactional(readOnly = true)
    public Payment get(String reference) {
        return repository.findByReference(reference)
                .orElseThrow(() -> new PaymentNotFoundException(reference));
    }

    @Transactional(readOnly = true)
    public Page<Payment> list(PaymentStatus status, Pageable pageable) {
        return status == null ? repository.findAll(pageable) : repository.findByStatus(status, pageable);
    }

    private Payment transition(Payment payment, PaymentStatus next, String reason) {
        PaymentStatus previous = payment.getStatus();
        try {
            payment.transitionTo(next, reason);
        } catch (IllegalStateException e) {
            throw new InvalidPaymentStateException(e.getMessage());
        }
        Payment saved = repository.save(payment);
        events.publishEvent(PaymentStatusChanged.from(saved, previous));
        return saved;
    }

    private static void validate(NewPaymentCommand c, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 64) {
            throw new PaymentValidationException("Idempotency-Key header is required (max 64 characters)");
        }
        if (c.debtorAccount().equalsIgnoreCase(c.creditorAccount())) {
            throw new PaymentValidationException("Debtor and creditor accounts must differ");
        }
        if (c.amount().signum() <= 0 || c.amount().compareTo(MAX_AMOUNT) > 0) {
            throw new PaymentValidationException("Amount must be greater than 0 and at most " + MAX_AMOUNT);
        }
        if (c.amount().stripTrailingZeros().scale() > 2) {
            throw new PaymentValidationException("Amount may have at most 2 decimal places");
        }
        if (!SUPPORTED_CURRENCIES.contains(c.currency())) {
            throw new PaymentValidationException("Unsupported currency " + c.currency());
        }
    }

    private static boolean sameRequest(Payment p, NewPaymentCommand c) {
        return p.getDebtorAccount().equals(c.debtorAccount())
                && p.getCreditorAccount().equals(c.creditorAccount())
                && p.getAmount().compareTo(c.amount()) == 0
                && p.getCurrency().equals(c.currency());
    }
}
