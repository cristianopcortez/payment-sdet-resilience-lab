package com.lab.payments.client;

import java.math.BigDecimal;

/** Authorize request owned by the test client. Tests pass this object instead of a JSON string. */
public record PaymentRequest(BigDecimal amount, String currency, String cardToken, String idempotencyKey) {}
