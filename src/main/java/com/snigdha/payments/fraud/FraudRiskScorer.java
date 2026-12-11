package com.snigdha.payments.fraud;

import com.snigdha.payments.domain.Payment;
import com.snigdha.payments.domain.RiskLevel;
import com.snigdha.payments.repository.PaymentRepository;
import com.snigdha.payments.service.NewPaymentCommand;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Explainable fraud-risk score for a new payment, computed before it is saved.
 *
 * <p>Model: logistic regression, {@code p = 1 / (1 + e^-(b0 + sum(w_i * x_i)))}, over features
 * built from the debtor's own payment history in DB2:</p>
 * <ul>
 *   <li>AMOUNT_SPIKE: how many standard deviations the amount is above the debtor's recent
 *       average (z-score, capped at 5; needs at least 3 past payments)</li>
 *   <li>NEW_BENEFICIARY: the debtor has never paid this creditor before</li>
 *   <li>HIGH_VELOCITY: payments by this debtor in the last hour beyond the first 3</li>
 *   <li>ROUND_AMOUNT: a round amount of 1,000 or more (common in scams)</li>
 *   <li>LARGE_AMOUNT: 50,000 or more</li>
 * </ul>
 *
 * <p>The weights are hand-set starting values. In production they would be learned by fitting
 * logistic regression on labelled fraud cases, and recalibrated as fraud patterns drift.
 * Logistic regression is used here because each weight is readable, so every decision can be
 * explained to an approver or an auditor.</p>
 */
@Component
public class FraudRiskScorer {

    static final double INTERCEPT = -4.0;
    static final Map<String, Double> WEIGHTS = Map.of(
            "AMOUNT_SPIKE", 0.9,     // per standard deviation above the debtor's average
            "NEW_BENEFICIARY", 1.6,
            "HIGH_VELOCITY", 0.8,    // per payment in the last hour beyond 3
            "ROUND_AMOUNT", 0.7,
            "LARGE_AMOUNT", 1.5);

    /** A feature must add at least this much to the logit to be shown as a reason. */
    static final double MIN_REASON_CONTRIBUTION = 0.5;
    static final int MIN_HISTORY_FOR_SPIKE = 3;
    static final double MAX_Z = 5.0;
    static final int VELOCITY_FREE_PAYMENTS = 3;
    static final BigDecimal ROUND_THRESHOLD = new BigDecimal("1000");
    static final BigDecimal LARGE_THRESHOLD = new BigDecimal("50000");

    private final PaymentRepository payments;
    private final int mediumThreshold;
    private final int highThreshold;

    public FraudRiskScorer(PaymentRepository payments,
                           @Value("${app.fraud.medium-threshold:40}") int mediumThreshold,
                           @Value("${app.fraud.high-threshold:75}") int highThreshold) {
        this.payments = payments;
        this.mediumThreshold = mediumThreshold;
        this.highThreshold = highThreshold;
    }

    public FraudAssessment assess(NewPaymentCommand payment) {
        Map<String, Double> features = features(payment);

        double logit = INTERCEPT;
        List<Map.Entry<String, Double>> contributions = new ArrayList<>();
        for (Map.Entry<String, Double> f : features.entrySet()) {
            double contribution = WEIGHTS.get(f.getKey()) * f.getValue();
            logit += contribution;
            if (contribution >= MIN_REASON_CONTRIBUTION) {
                contributions.add(Map.entry(f.getKey(), contribution));
            }
        }
        double probability = 1.0 / (1.0 + Math.exp(-logit));
        int score = (int) Math.round(probability * 100);

        List<String> reasons = contributions.stream()
                .sorted(Map.Entry.<String, Double>comparingByValue(Comparator.reverseOrder()))
                .limit(3)
                .map(Map.Entry::getKey)
                .toList();

        return new FraudAssessment(score, levelFor(score), reasons);
    }

    RiskLevel levelFor(int score) {
        if (score >= highThreshold) {
            return RiskLevel.HIGH;
        }
        return score >= mediumThreshold ? RiskLevel.MEDIUM : RiskLevel.LOW;
    }

    Map<String, Double> features(NewPaymentCommand p) {
        String debtor = p.debtorAccount();
        BigDecimal amount = p.amount();

        List<Payment> history = payments.findTop20ByDebtorAccountOrderByCreatedAtDesc(debtor);
        double spike = amountZScore(amount.doubleValue(), history);

        boolean newBeneficiary = !payments.existsByDebtorAccountAndCreditorAccount(debtor, p.creditorAccount());

        long lastHour = payments.countByDebtorAccountAndCreatedAtAfter(debtor, Instant.now().minus(Duration.ofHours(1)));
        double velocity = Math.max(0, lastHour - VELOCITY_FREE_PAYMENTS);

        boolean round = amount.compareTo(ROUND_THRESHOLD) >= 0
                && amount.remainder(ROUND_THRESHOLD).signum() == 0;
        boolean large = amount.compareTo(LARGE_THRESHOLD) >= 0;

        return Map.of(
                "AMOUNT_SPIKE", spike,
                "NEW_BENEFICIARY", newBeneficiary ? 1.0 : 0.0,
                "HIGH_VELOCITY", velocity,
                "ROUND_AMOUNT", round ? 1.0 : 0.0,
                "LARGE_AMOUNT", large ? 1.0 : 0.0);
    }

    /** Positive z-score of the amount against recent history; 0 when there is too little history. */
    static double amountZScore(double amount, List<Payment> history) {
        if (history.size() < MIN_HISTORY_FOR_SPIKE) {
            return 0.0;
        }
        double mean = history.stream().mapToDouble(h -> h.getAmount().doubleValue()).average().orElse(0);
        double variance = history.stream()
                .mapToDouble(h -> Math.pow(h.getAmount().doubleValue() - mean, 2))
                .sum() / history.size();
        // Floor the spread so a debtor who always pays the same amount does not divide by ~0
        double std = Math.max(Math.sqrt(variance), Math.max(mean * 0.10, 1.0));
        double z = (amount - mean) / std;
        return Math.min(Math.max(z, 0.0), MAX_Z);
    }
}
