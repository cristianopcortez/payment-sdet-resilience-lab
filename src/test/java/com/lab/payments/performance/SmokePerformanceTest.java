package com.lab.payments.performance;

import static org.assertj.core.api.Assertions.assertThat;

import com.lab.payments.client.PaymentRequest;
import com.lab.payments.support.BaseIntegrationTest;
import com.lab.payments.support.PaymentRequestBuilder;
import java.util.UUID;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;

/**
 * Smoke calls measured after one warm-up request. Methods stay on one thread so the warm-up
 * finishes before the budget applies.
 */
@Tag("smoke")
@Execution(ExecutionMode.SAME_THREAD)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SmokePerformanceTest extends BaseIntegrationTest {

    private static String transactionId;

    @Test
    @Order(1)
    void warmsUpTheSmokeSample() {
        PaymentRequest request = PaymentRequestBuilder.aPayment().build();
        stubApproved(request.cardToken());
        var created = payments().authorize(request);
        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(payments().transactionId(created)).isNotBlank();
    }

    @Test
    @Order(2)
    void authorizesWithinTheSmokeBudget() {
        PaymentRequest request = PaymentRequestBuilder.aPayment().build();
        stubApproved(request.cardToken());
        var created = payments().authorize(request);
        assertThat(created.statusCode()).isEqualTo(201);
        transactionId = payments().transactionId(created);
        assertThat(SmokeSlaExtension.observedTests()).contains("warmsUpTheSmokeSample()");
    }

    @Test
    @Order(3)
    void readsAuthorizedPaymentWithinTheSmokeBudget() {
        assertThat(payments().getPayment(transactionId).statusCode()).isEqualTo(200);
    }
}
