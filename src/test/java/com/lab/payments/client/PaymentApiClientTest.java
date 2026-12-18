package com.lab.payments.client;

import static org.assertj.core.api.Assertions.assertThat;

import com.lab.payments.support.BaseIntegrationTest;
import com.lab.payments.support.PaymentRequestBuilder;
import io.restassured.response.Response;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Exercises the API only through {@link PaymentApiClient} and {@link PromotionApiClient}. */
@Tag("regression")
class PaymentApiClientTest extends BaseIntegrationTest {

    @Test
    void authorizeGetAndRefundStayBehindTheClient() {
        PaymentRequest request = PaymentRequestBuilder.aPayment().build();
        stubApproved(request.cardToken());

        Response created = payments().authorize(request);
        assertThat(created.statusCode()).isEqualTo(201);
        String transactionId = payments().transactionId(created);
        assertThat(transactionId).isNotBlank();

        Response fetched = payments().getPayment(transactionId);
        assertThat(fetched.statusCode()).isEqualTo(200);
        assertThat(fetched.jsonPath().getString("status")).isEqualTo("AUTHORIZED");
        assertThat(fetched.jsonPath().getString("currency")).isEqualTo(request.currency());

        Response refunded = payments().refund(transactionId);
        assertThat(refunded.statusCode()).isEqualTo(200);
        assertThat(refunded.jsonPath().getString("status")).isEqualTo("REFUNDED");

        Response secondRefund = payments().refund(transactionId);
        assertThat(secondRefund.statusCode()).isEqualTo(422);
    }

    @Test
    void repeatedIdempotencyKeyConflicts() {
        PaymentRequest request = PaymentRequestBuilder.aPayment().build();
        stubApproved(request.cardToken());

        assertThat(payments().authorize(request).statusCode()).isEqualTo(201);
        assertThat(payments().authorize(request).statusCode()).isEqualTo(409);
    }

    @Test
    void unknownPaymentIsNotFound() {
        assertThat(payments().getPayment(UUID.randomUUID().toString()).statusCode()).isEqualTo(404);
    }

    @Test
    void nonPositiveAmountIsRejected() {
        PaymentRequest request = PaymentRequestBuilder.aPayment().amount(BigDecimal.ZERO).build();
        assertThat(payments().authorize(request).statusCode()).isEqualTo(400);
    }

    @Test
    void cashbackQuoteIsRequestedThroughThePromotionClient() {
        Response response = promotions().cashback(new BigDecimal("20.00"));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.jsonPath().getString("rule")).isIn("STANDARD", "WEEKEND_BOOST");
        assertThat(response.jsonPath().getDouble("cashback")).isPositive();
    }
}
