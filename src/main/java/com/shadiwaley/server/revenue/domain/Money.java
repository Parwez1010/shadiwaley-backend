package com.shadiwaley.server.revenue.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Money {
    private Money() { }

    public static BigDecimal exactAmount(BigDecimal amount) {
        if (amount == null || amount.signum() < 0 || amount.precision() - amount.scale() > 10)
            throw new IllegalArgumentException("Invalid amount");
        try {
            return amount.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("Amount must have no fractional paise", ex);
        }
    }

    public static long paise(BigDecimal amount, String currency) {
        if (!"INR".equals(currency)) throw new IllegalArgumentException("Only INR checkout is supported");
        return exactAmount(amount).movePointRight(2).longValueExact();
    }
}
