package com.lab.payments.client;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import io.restassured.response.Response;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Exercises the API only through {@link PaymentApiClient} and {@link PromotionApiClient}. */
@Tag("regression")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PaymentApiClientTest {

    private static final WireMockServer WIRE_MOCK = start();

    @LocalServerPort
    private int port;

    private PaymentApiClient payments;
    private PromotionApiClient promotions;

    @DynamicPropertySource
    static void fraudBaseUrl(DynamicPropertyRegistry registry) {
        registry.add("fraud-check.base-url", () -> "http://127.0.0.1:" + WIRE_MOCK.port());
    }

    @BeforeEach
    void clients() {
        payments = new PaymentApiClient(port);
        promotions = new PromotionApiClient(port);
    }

    @AfterAll
    static void stop() {
        WIRE_MOCK.stop();
    }

    @Test
    void authorizeGetAndRefundStayBehindTheClient() {
        PaymentRequest request = uniquePayment();
        stubApproved(request.cardToken());

        Response created = payments.authorize(request);
        assertThat(created.statusCode()).isEqualTo(201);
        String transactionId = payments.transactionId(created);
        assertThat(transactionId).isNotBlank();

        Response fetched = payments.getPayment(transactionId);
        assertThat(fetched.statusCode()).isEqualTo(200);
        assertThat(fetched.jsonPath().getString("status")).isEqualTo("AUTHORIZED");
        assertThat(fetched.jsonPath().getString("currency")).isEqualTo(request.currency());

        Response refunded = payments.refund(transactionId);
        assertThat(refunded.statusCode()).isEqualTo(200);
        assertThat(refunded.jsonPath().getString("status")).isEqualTo("REFUNDED");

        Response secondRefund = payments.refund(transactionId);
        assertThat(secondRefund.statusCode()).isEqualTo(422);
    }

    @Test
    void repeatedIdempotencyKeyConflicts() {
        PaymentRequest request = uniquePayment();
        stubApproved(request.cardToken());

        assertThat(payments.authorize(request).statusCode()).isEqualTo(201);
        assertThat(payments.authorize(request).statusCode()).isEqualTo(409);
    }

    @Test
    void unknownPaymentIsNotFound() {
        assertThat(payments.getPayment(UUID.randomUUID().toString()).statusCode()).isEqualTo(404);
    }

    @Test
    void nonPositiveAmountIsRejected() {
        PaymentRequest request = new PaymentRequest(
                BigDecimal.ZERO, "USD", "tok_" + UUID.randomUUID(), UUID.randomUUID().toString());
        assertThat(payments.authorize(request).statusCode()).isEqualTo(400);
    }

    @Test
    void cashbackQuoteIsRequestedThroughThePromotionClient() {
        Response response = promotions.cashback(new BigDecimal("20.00"));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.jsonPath().getString("rule")).isIn("STANDARD", "WEEKEND_BOOST");
        assertThat(response.jsonPath().getDouble("cashback")).isPositive();
    }

    private static PaymentRequest uniquePayment() {
        return new PaymentRequest(
                new BigDecimal("19.90"), "USD", "tok_" + UUID.randomUUID(), UUID.randomUUID().toString());
    }

    private static void stubApproved(String cardToken) {
        synchronized (WIRE_MOCK) {
            WIRE_MOCK.stubFor(post(urlEqualTo("/fraud/check"))
                    .withRequestBody(matchingJsonPath("$.cardToken", equalTo(cardToken)))
                    .willReturn(okJson("{\"approved\":true,\"score\":7}")));
        }
    }

    private static WireMockServer start() {
        WireMockServer server = new WireMockServer(
                WireMockConfiguration.wireMockConfig().bindAddress("127.0.0.1").dynamicPort());
        server.start();
        return server;
    }
}
