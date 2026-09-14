package com.shadiwaley.server.revenue.application.service;

import com.shadiwaley.server.revenue.domain.Money;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.*;

class MoneyTest {
    @Test void convertsExactlyWithoutRoundingOrIntegerOverflow() {
        assertThat(Money.paise(new BigDecimal("123.45"), "INR")).isEqualTo(12345L);
        assertThat(Money.paise(new BigDecimal("9999999999.99"), "INR")).isEqualTo(999999999999L);
        assertThat(Money.paise(new BigDecimal("0.01"), "INR")).isEqualTo(1L);
        assertThatThrownBy(() -> Money.paise(new BigDecimal("1.001"), "INR")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.paise(new BigDecimal("-1"), "INR")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.paise(new BigDecimal("1"), "USD")).isInstanceOf(IllegalArgumentException.class);
    }
}
