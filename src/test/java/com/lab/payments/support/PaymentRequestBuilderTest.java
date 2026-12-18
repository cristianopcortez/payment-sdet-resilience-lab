package com.lab.payments.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PaymentRequestBuilderTest {

    @Test
    void eachBuilderGetsItsOwnIdentity() {
        var first = PaymentRequestBuilder.aPayment().build();
        var second = PaymentRequestBuilder.aPayment().build();

        assertThat(first.idempotencyKey()).isNotEqualTo(second.idempotencyKey());
        assertThat(first.cardToken()).isNotEqualTo(second.cardToken());
    }

    @Test
    void explicitIdempotencyKeyIsPreserved() {
        var request = PaymentRequestBuilder.aPayment().idempotencyKey("same-key").build();
        assertThat(request.idempotencyKey()).isEqualTo("same-key");
    }
}
