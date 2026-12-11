package com.snigdha.payments.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "PAYMENT", indexes = {
        @Index(name = "UX_PAYMENT_REFERENCE", columnList = "REFERENCE", unique = true),
        @Index(name = "UX_PAYMENT_IDEMPOTENCY", columnList = "IDEMPOTENCY_KEY", unique = true)
})
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "REFERENCE", nullable = false, length = 36)
    private String reference;

    @Column(name = "IDEMPOTENCY_KEY", nullable = false, length = 64)
    private String idempotencyKey;

    @Column(name = "DEBTOR_ACCOUNT", nullable = false, length = 34)
    private String debtorAccount;

    @Column(name = "CREDITOR_ACCOUNT", nullable = false, length = 34)
    private String creditorAccount;

    // DECIMAL(19,4) maps cleanly to DB2 and avoids floating-point rounding on money
    @Column(name = "AMOUNT", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(name = "CURRENCY", nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "STATUS", nullable = false, length = 16)
    private PaymentStatus status;

    @Column(name = "STATUS_REASON", length = 255)
    private String statusReason;

    @Column(name = "RISK_SCORE")
    private Integer riskScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "RISK_LEVEL", length = 8)
    private RiskLevel riskLevel;

    @Column(name = "RISK_REASONS", length = 255)
    private String riskReasons;

    @Column(name = "CREATED_BY", nullable = false, length = 128)
    private String createdBy;

    @Column(name = "CREATED_AT", nullable = false)
    private Instant createdAt;

    @Column(name = "UPDATED_AT", nullable = false)
    private Instant updatedAt;

    // Optimistic locking: two approvers acting on the same payment cannot both win
    @Version
    @Column(name = "VERSION", nullable = false)
    private long version;

    protected Payment() {
        // for JPA
    }

    public static Payment initiate(String idempotencyKey, String debtorAccount, String creditorAccount,
                                   BigDecimal amount, String currency, String createdBy) {
        Payment p = new Payment();
        p.reference = UUID.randomUUID().toString();
        p.idempotencyKey = idempotencyKey;
        p.debtorAccount = debtorAccount;
        p.creditorAccount = creditorAccount;
        p.amount = amount;
        p.currency = currency;
        p.status = PaymentStatus.PENDING;
        p.createdBy = createdBy;
        p.createdAt = Instant.now();
        p.updatedAt = p.createdAt;
        return p;
    }

    /** Records the fraud-risk assessment made when the payment was created. */
    public void applyRiskAssessment(int score, RiskLevel level, String reasons) {
        this.riskScore = score;
        this.riskLevel = level;
        this.riskReasons = reasons;
    }

    /**
     * Moves the payment to the next status, enforcing the lifecycle rules.
     *
     * @throws IllegalStateException if the transition is not allowed
     */
    public void transitionTo(PaymentStatus next, String reason) {
        if (!status.canMoveTo(next)) {
            throw new IllegalStateException(
                    "Payment " + reference + " cannot move from " + status + " to " + next);
        }
        this.status = next;
        this.statusReason = reason;
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getReference() { return reference; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getDebtorAccount() { return debtorAccount; }
    public String getCreditorAccount() { return creditorAccount; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public PaymentStatus getStatus() { return status; }
    public String getStatusReason() { return statusReason; }
    public Integer getRiskScore() { return riskScore; }
    public RiskLevel getRiskLevel() { return riskLevel; }
    public String getRiskReasons() { return riskReasons; }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
