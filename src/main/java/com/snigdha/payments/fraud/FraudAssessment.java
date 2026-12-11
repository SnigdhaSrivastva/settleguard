package com.snigdha.payments.fraud;

import com.snigdha.payments.domain.RiskLevel;

import java.util.List;

/**
 * Result of scoring one payment.
 *
 * @param score   0-100, the model's estimated fraud probability as a percentage
 * @param level   LOW, MEDIUM or HIGH based on configured thresholds
 * @param reasons reason codes for the features that raised the score most, highest first,
 *                so an approver can see WHY a payment was flagged
 */
public record FraudAssessment(int score, RiskLevel level, List<String> reasons) {

    public String reasonsAsText() {
        return String.join(",", reasons);
    }
}
