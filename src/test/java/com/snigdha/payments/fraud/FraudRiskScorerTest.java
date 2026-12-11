package com.snigdha.payments.fraud;

import com.snigdha.payments.domain.Payment;
import com.snigdha.payments.domain.RiskLevel;
import com.snigdha.payments.repository.PaymentRepository;
import com.snigdha.payments.service.NewPaymentCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FraudRiskScorerTest {

    @Mock
    PaymentRepository payments;

    FraudRiskScorer scorer;

    @BeforeEach
    void setUp() {
        scorer = new FraudRiskScorer(payments, 40, 75);
    }

    @Test
    void routinePaymentToKnownBeneficiaryIsLowRisk() {
        history("ACC1", 200, 220, 180, 210);
        when(payments.existsByDebtorAccountAndCreditorAccount("ACC1", "ACC2")).thenReturn(true);
        when(payments.countByDebtorAccountAndCreatedAtAfter(anyString(), any())).thenReturn(1L);

        FraudAssessment result = scorer.assess(cmd("ACC1", "ACC2", "205.00"));

        assertThat(result.level()).isEqualTo(RiskLevel.LOW);
        assertThat(result.score()).isLessThan(10);
        assertThat(result.reasons()).isEmpty();
    }

    @Test
    void largeSpikeToNewBeneficiaryIsHighRiskAndExplained() {
        history("ACC1", 200, 220, 180, 210);
        when(payments.existsByDebtorAccountAndCreditorAccount("ACC1", "ACC9")).thenReturn(false);
        when(payments.countByDebtorAccountAndCreatedAtAfter(anyString(), any())).thenReturn(1L);

        FraudAssessment result = scorer.assess(cmd("ACC1", "ACC9", "9000.00"));

        assertThat(result.level()).isEqualTo(RiskLevel.HIGH);
        assertThat(result.score()).isGreaterThanOrEqualTo(75);
        assertThat(result.reasons()).first().isEqualTo("AMOUNT_SPIKE");
        assertThat(result.reasons()).contains("NEW_BENEFICIARY", "ROUND_AMOUNT");
    }

    @Test
    void burstOfPaymentsRaisesVelocityFeature() {
        history("ACC1");
        when(payments.existsByDebtorAccountAndCreditorAccount("ACC1", "ACC2")).thenReturn(true);
        when(payments.countByDebtorAccountAndCreatedAtAfter(anyString(), any())).thenReturn(8L);

        FraudAssessment result = scorer.assess(cmd("ACC1", "ACC2", "50.00"));

        assertThat(scorer.features(cmd("ACC1", "ACC2", "50.00"))).containsEntry("HIGH_VELOCITY", 5.0);
        assertThat(result.reasons()).containsExactly("HIGH_VELOCITY");
        assertThat(result.level()).isEqualTo(RiskLevel.MEDIUM);
    }

    @Test
    void spikeNeedsEnoughHistoryAndIsCapped() {
        assertThat(FraudRiskScorer.amountZScore(10_000, payments(100, 100))).isZero();
        assertThat(FraudRiskScorer.amountZScore(1_000_000, payments(100, 110, 90, 105))).isEqualTo(5.0);
        assertThat(FraudRiskScorer.amountZScore(50, payments(100, 110, 90, 105))).isZero();
    }

    @Test
    void thresholdsMapScoresToLevels() {
        assertThat(scorer.levelFor(39)).isEqualTo(RiskLevel.LOW);
        assertThat(scorer.levelFor(40)).isEqualTo(RiskLevel.MEDIUM);
        assertThat(scorer.levelFor(75)).isEqualTo(RiskLevel.HIGH);
    }

    private void history(String debtor, double... amounts) {
        when(payments.findTop20ByDebtorAccountOrderByCreatedAtDesc(debtor)).thenReturn(payments(amounts));
    }

    private static List<Payment> payments(double... amounts) {
        return IntStream.range(0, amounts.length)
                .mapToObj(i -> Payment.initiate("k" + i, "ACC1", "ACC2",
                        BigDecimal.valueOf(amounts[i]), "USD", "alice"))
                .toList();
    }

    private static NewPaymentCommand cmd(String debtor, String creditor, String amount) {
        return new NewPaymentCommand(debtor, creditor, new BigDecimal(amount), "USD");
    }
}
