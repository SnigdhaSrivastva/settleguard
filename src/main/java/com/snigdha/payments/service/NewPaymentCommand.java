package com.snigdha.payments.service;

import java.math.BigDecimal;

public record NewPaymentCommand(
        String debtorAccount,
        String creditorAccount,
        BigDecimal amount,
        String currency) {
}
