package com.snigdha.payments.recon;

import com.snigdha.payments.domain.Payment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** One reconciliation outcome per payment per run date. Everything except MATCHED is a "break". */
@Entity
@Table(name = "RECON_RESULT", indexes = {
        @Index(name = "IX_RECON_RUN_REF", columnList = "RUN_DATE, REFERENCE")
})
public class ReconResult {

    public enum Type {
        MATCHED,
        AMOUNT_MISMATCH,
        CURRENCY_MISMATCH,
        STATUS_MISMATCH,
        MISSING_IN_LEDGER,  // in the bank's file, not in our DB2 ledger
        MISSING_IN_FILE     // settled in our ledger, absent from the bank's file
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "RUN_DATE", nullable = false)
    private LocalDate runDate;

    @Column(name = "REFERENCE", nullable = false, length = 64)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(name = "RESULT_TYPE", nullable = false, length = 24)
    private Type type;

    @Column(name = "LEDGER_AMOUNT", precision = 19, scale = 4)
    private BigDecimal ledgerAmount;

    @Column(name = "FILE_AMOUNT", precision = 19, scale = 4)
    private BigDecimal fileAmount;

    @Column(name = "LEDGER_STATUS", length = 16)
    private String ledgerStatus;

    @Column(name = "FILE_STATUS", length = 16)
    private String fileStatus;

    @Column(name = "DETAIL", length = 255)
    private String detail;

    @Column(name = "CREATED_AT", nullable = false)
    private Instant createdAt;

    protected ReconResult() {
        // for JPA
    }

    ReconResult(LocalDate runDate, String reference, Type type, BigDecimal ledgerAmount, BigDecimal fileAmount,
                String ledgerStatus, String fileStatus, String detail) {
        this.runDate = runDate;
        this.reference = reference;
        this.type = type;
        this.ledgerAmount = ledgerAmount;
        this.fileAmount = fileAmount;
        this.ledgerStatus = ledgerStatus;
        this.fileStatus = fileStatus;
        this.detail = detail;
        this.createdAt = Instant.now();
    }

    static ReconResult missingInFile(LocalDate runDate, Payment p) {
        return new ReconResult(runDate, p.getReference(), Type.MISSING_IN_FILE, p.getAmount(), null,
                p.getStatus().name(), null, "Settled in ledger but not in the settlement file");
    }

    public Long getId() { return id; }
    public LocalDate getRunDate() { return runDate; }
    public String getReference() { return reference; }
    public Type getType() { return type; }
    public BigDecimal getLedgerAmount() { return ledgerAmount; }
    public BigDecimal getFileAmount() { return fileAmount; }
    public String getLedgerStatus() { return ledgerStatus; }
    public String getFileStatus() { return fileStatus; }
    public String getDetail() { return detail; }
    public Instant getCreatedAt() { return createdAt; }
}
