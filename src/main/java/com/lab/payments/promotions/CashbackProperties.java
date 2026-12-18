package com.lab.payments.promotions;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Promotional rules; intentionally volatile (change by config and by day of week). */
@ConfigurationProperties(prefix = "promotions.cashback")
public record CashbackProperties(Boolean enabled, BigDecimal weekdayRate, BigDecimal weekendRate, BigDecimal maxCashback) {

    public CashbackProperties {
        if (enabled == null) enabled = true;
        if (weekdayRate == null) weekdayRate = new BigDecimal("0.02");
        if (weekendRate == null) weekendRate = new BigDecimal("0.05");
        if (maxCashback == null) maxCashback = new BigDecimal("50.00");
    }
}