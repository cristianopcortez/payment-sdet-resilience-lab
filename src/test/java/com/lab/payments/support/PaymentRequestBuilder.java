package com.lab.payments.support;

import com.lab.payments.client.PaymentRequest;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Builds an authorize request with a fresh idempotency key and card token per instance,
 * so parallel tests never share identity by accident. Callers that need one shared key
 * (the concurrency scenario) set it explicitly.
 */
public final class PaymentRequestBuilder {

    private BigDecimal amount = new BigDecimal("19.90");
    private String currency = "USD";
    private String cardToken = "tok_" + UUID.randomUUID();
    private String idempotencyKey = UUID.randomUUID().toString();

    public static PaymentRequestBuilder aPayment() {
        return new PaymentRequestBuilder();
    }

    public PaymentRequestBuilder amount(BigDecimal amount) {
        this.amount = amount;
        return this;
    }

    public PaymentRequestBuilder currency(String currency) {
        this.currency = currency;
        return this;
    }

    public PaymentRequestBuilder cardToken(String cardToken) {
        this.cardToken = cardToken;
        return this;
    }

    public PaymentRequestBuilder idempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
        return this;
    }

    public PaymentRequest build() {
        return new PaymentRequest(amount, currency, cardToken, idempotencyKey);
    }
}
