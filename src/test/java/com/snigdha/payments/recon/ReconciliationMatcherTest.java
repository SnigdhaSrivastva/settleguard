package com.snigdha.payments.recon;

import com.snigdha.payments.domain.Payment;
import com.snigdha.payments.domain.PaymentStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class ReconciliationMatcherTest {

    private final ReconciliationMatcher matcher = new ReconciliationMatcher();
    private final LocalDate runDate = LocalDate.parse("2026-12-11");

    @Test
    void matchingAmountCurrencyAndStatusIsMatched() {
        Payment p = settled("250.00", "USD");
        ReconResult r = matcher.match(runDate, line(p.getReference(), "250.0", "USD", "SETTLED"), Optional.of(p));
        assertThat(r.getType()).isEqualTo(ReconResult.Type.MATCHED);
    }

    @Test
    void differentAmountIsAnAmountMismatchWithTheDifference() {
        Payment p = settled("250.00", "USD");
        ReconResult r = matcher.match(runDate, line(p.getReference(), "245.50", "USD", "SETTLED"), Optional.of(p));
        assertThat(r.getType()).isEqualTo(ReconResult.Type.AMOUNT_MISMATCH);
        assertThat(r.getDetail()).contains("-4.5");
    }

    @Test
    void currencyIsCheckedBeforeAmount() {
        Payment p = settled("250.00", "USD");
        ReconResult r = matcher.match(runDate, line(p.getReference(), "99.00", "EUR", "SETTLED"), Optional.of(p));
        assertThat(r.getType()).isEqualTo(ReconResult.Type.CURRENCY_MISMATCH);
    }

    @Test
    void bankSettledButLedgerDidNotIsAStatusMismatch() {
        Payment p = Payment.initiate("k1", "ACC1", "ACC2", new BigDecimal("250.00"), "USD", "alice");
        ReconResult r = matcher.match(runDate, line(p.getReference(), "250.00", "USD", "SETTLED"), Optional.of(p));
        assertThat(r.getType()).isEqualTo(ReconResult.Type.STATUS_MISMATCH);
        assertThat(r.getLedgerStatus()).isEqualTo("PENDING");
    }

    @Test
    void unknownReferenceIsMissingInLedger() {
        ReconResult r = matcher.match(runDate, line("nope", "10.00", "USD", "SETTLED"), Optional.empty());
        assertThat(r.getType()).isEqualTo(ReconResult.Type.MISSING_IN_LEDGER);
        assertThat(r.getFileAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void runDateParameterAcceptsLocalDateOrIsoString() {
        assertThat(ReconciliationJobConfig.runDate(runDate)).isEqualTo(runDate);
        assertThat(ReconciliationJobConfig.runDate("2026-12-11")).isEqualTo(runDate);
    }

    private static Payment settled(String amount, String currency) {
        Payment p = Payment.initiate("k-" + amount, "ACC1", "ACC2", new BigDecimal(amount), currency, "alice");
        p.transitionTo(PaymentStatus.AUTHORIZED, "ok");
        p.transitionTo(PaymentStatus.SETTLED, "ok");
        return p;
    }

    private static SettlementLine line(String reference, String amount, String currency, String status) {
        return new SettlementLine(reference, new BigDecimal(amount), currency, status);
    }
}
