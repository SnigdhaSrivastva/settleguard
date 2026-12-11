package com.snigdha.payments.recon;

import java.math.BigDecimal;

/** One line of the clearing house's daily settlement file: reference,amount,currency,status */
public record SettlementLine(String reference, BigDecimal amount, String currency, String status) {
}
