package com.snigdha.payments.domain;

/** Outcome of the fraud-risk score: LOW passes, MEDIUM is flagged for the approver, HIGH is auto-rejected. */
public enum RiskLevel {
    LOW,
    MEDIUM,
    HIGH
}
