package com.lab.payments.web;

import com.lab.payments.domain.Payment;
import com.lab.payments.domain.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(
        String transactionId,
        BigDecimal amount,
        String currency,
        PaymentStatus status,
        Instant createdAt,
        Instant refundedAt) {

    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.transactionId(), p.amount(), p.currency(), p.status(), p.createdAt(), p.refundedAt());
    }
}