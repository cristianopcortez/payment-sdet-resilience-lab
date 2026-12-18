package com.lab.payments.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.lab.payments.client.PaymentRequest;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

/**
 * Functional smoke of the payment lifecycle. Kept as a single test method so the smoke SLA
 * treats it as this class's warm-up sample; the latency budget is enforced in the performance package.
 */
@Tag("smoke")
@Execution(ExecutionMode.SAME_THREAD)
class PaymentLifecycleSmokeTest extends BaseIntegrationTest {

    @Test
    void authorizeGetRefundAndMissingPayment() {
        PaymentRequest request = PaymentRequestBuilder.aPayment().build();
        stubApproved(request.cardToken());

        var created = payments().authorize(request);
        assertThat(created.statusCode()).isEqualTo(201);
        String transactionId = payments().transactionId(created);

        assertThat(payments().getPayment(transactionId).statusCode()).isEqualTo(200);
        assertThat(payments().refund(transactionId).statusCode()).isEqualTo(200);
        assertThat(payments().refund(transactionId).statusCode()).isEqualTo(422);
        assertThat(payments().getPayment(UUID.randomUUID().toString()).statusCode()).isEqualTo(404);
    }
}
