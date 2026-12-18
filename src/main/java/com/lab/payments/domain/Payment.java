package com.lab.payments.domain;

import java.math.BigDecimal;
import java.time.Instant;

/** Immutable payment aggregate; state transitions return new instances. */
public record Payment(
        String transactionId,
        String idempotencyKey,
        BigDecimal amount,
        String currency,
        String cardToken,
        PaymentStatus status,
        Instant createdAt,
        Instant refundedAt) {

    public boolean isRefunded() {
        return status == PaymentStatus.REFUNDED;
    }

    public Payment refund(Instant at) {
        return new Payment(transactionId, idempotencyKey, amount, currency, cardToken, PaymentStatus.REFUNDED, createdAt, at);
    }
}