package com.snigdha.payments.recon;

import com.snigdha.payments.domain.Payment;
import com.snigdha.payments.domain.PaymentStatus;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Compares one settlement-file line with our ledger record. Pure logic with no I/O,
 * so every rule is unit tested. Checks run from most to least serious.
 */
@Component
public class ReconciliationMatcher {

    public ReconResult match(LocalDate runDate, SettlementLine line, Optional<Payment> ledger) {
        if (ledger.isEmpty()) {
            return new ReconResult(runDate, line.reference(), ReconResult.Type.MISSING_IN_LEDGER,
                    null, line.amount(), null, line.status(), "In settlement file but not in ledger");
        }
        Payment p = ledger.get();
        ReconResult.Type type;
        String detail;
        if (!p.getCurrency().equalsIgnoreCase(line.currency())) {
            type = ReconResult.Type.CURRENCY_MISMATCH;
            detail = "Ledger " + p.getCurrency() + " vs file " + line.currency();
        } else if (p.getAmount().compareTo(line.amount()) != 0) {
            type = ReconResult.Type.AMOUNT_MISMATCH;
            detail = "Ledger " + p.getAmount().stripTrailingZeros().toPlainString()
                    + " vs file " + line.amount().stripTrailingZeros().toPlainString()
                    + " (difference " + line.amount().subtract(p.getAmount()).stripTrailingZeros().toPlainString() + ")";
        } else if (PaymentStatus.SETTLED.name().equalsIgnoreCase(line.status())
                && p.getStatus() != PaymentStatus.SETTLED) {
            type = ReconResult.Type.STATUS_MISMATCH;
            detail = "Bank settled it but ledger says " + p.getStatus();
        } else {
            type = ReconResult.Type.MATCHED;
            detail = null;
        }
        return new ReconResult(runDate, p.getReference(), type, p.getAmount(), line.amount(),
                p.getStatus().name(), line.status(), detail);
    }
}
