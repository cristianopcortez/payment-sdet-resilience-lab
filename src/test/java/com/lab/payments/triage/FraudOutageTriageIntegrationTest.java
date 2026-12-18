package com.lab.payments.triage;

import static org.assertj.core.api.Assertions.assertThat;

import com.lab.payments.client.PaymentRequest;
import com.lab.payments.support.BaseIntegrationTest;
import com.lab.payments.support.PaymentRequestBuilder;
import io.restassured.response.Response;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.parallel.ResourceLock;

/**
 * Proves a fraud-service timeout or 5xx becomes HTTP 503 and does not persist a payment.
 * A second authorize with the same idempotency key must call fraud again (another 503), not 409.
 */
@Tag("regression")
@ResourceLock("wiremock")
@Timeout(20)
class FraudOutageTriageIntegrationTest extends BaseIntegrationTest {

    @Test
    void readTimeoutReturns503AndPersistsNothing() {
        PaymentRequest request = PaymentRequestBuilder.aPayment().build();
        stubFraudDelay(request.cardToken(), 2_500);

        Response first = payments().authorize(request);
        Response second = payments().authorize(request);

        assertOutage(first, second, request.cardToken());
    }

    @Test
    void upstream5xxReturns503AndPersistsNothing() {
        PaymentRequest request = PaymentRequestBuilder.aPayment().build();
        stubFraudStatus(request.cardToken(), 500);

        Response first = payments().authorize(request);
        Response second = payments().authorize(request);

        assertOutage(first, second, request.cardToken());
    }

    @Test
    void invalidAuthorizePayloadIs400() {
        PaymentRequest request = PaymentRequestBuilder.aPayment()
                .amount(java.math.BigDecimal.ZERO)
                .currency("US")
                .cardToken("")
                .idempotencyKey("")
                .build();

        Response response = payments().authorize(request);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(FailureClassifier.classify(
                        new AssertionError("expected 201 but was " + response.statusCode() + " Validation failed")))
                .isEqualTo(FailureCategory.INVALID_TEST_DATA);
    }

    private void assertOutage(Response first, Response second, String cardToken) {
        assertThat(first.statusCode()).isEqualTo(503);
        assertThat(second.statusCode()).isEqualTo(503);
        assertThat(first.asString()).contains("Fraud check unavailable");
        verifyFraudCalls(cardToken, 2);
        assertThat(FailureClassifier.classify(
                        new AssertionError("expected 201 but was " + first.statusCode() + " Service Unavailable")))
                .isEqualTo(FailureCategory.ENVIRONMENT_INFRA_TIMEOUT);
    }
}
