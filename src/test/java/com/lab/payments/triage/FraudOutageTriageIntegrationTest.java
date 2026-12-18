package com.lab.payments.triage;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Tag;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Proves a fraud-service timeout or 5xx becomes HTTP 503 and does not persist a payment.
 * A second authorize with the same idempotency key must call fraud again (another 503), not 409.
 */
@Tag("regression")
@ResourceLock("wiremock")
@Timeout(20)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FraudOutageTriageIntegrationTest {

    private static final WireMockServer WIRE_MOCK = startWireMock();

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void fraudBaseUrl(DynamicPropertyRegistry registry) {
        registry.add("fraud-check.base-url", () -> "http://127.0.0.1:" + WIRE_MOCK.port());
    }

    @AfterAll
    static void stopWireMock() {
        WIRE_MOCK.stop();
    }

    @Test
    void readTimeoutReturns503AndPersistsNothing() {
        String cardToken = uniqueToken();
        String idempotencyKey = UUID.randomUUID().toString();
        stub(post(urlEqualTo("/fraud/check"))
                .withRequestBody(matchingJsonPath("$.cardToken", equalTo(cardToken)))
                .willReturn(okJson("{\"approved\":true,\"score\":1}").withFixedDelay(2_500)));

        Response first = authorize(cardToken, idempotencyKey);
        Response second = authorize(cardToken, idempotencyKey);

        assertOutage(first, second, cardToken);
    }

    @Test
    void upstream5xxReturns503AndPersistsNothing() {
        String cardToken = uniqueToken();
        String idempotencyKey = UUID.randomUUID().toString();
        stub(post(urlEqualTo("/fraud/check"))
                .withRequestBody(matchingJsonPath("$.cardToken", equalTo(cardToken)))
                .willReturn(aResponse().withStatus(500).withHeader("Content-Type", "application/json")
                        .withBody("{\"error\":\"fraud-down\"}")));

        Response first = authorize(cardToken, idempotencyKey);
        Response second = authorize(cardToken, idempotencyKey);

        assertOutage(first, second, cardToken);
    }

    @Test
    void invalidAuthorizePayloadIs400() {
        Response response = given()
                .baseUri("http://127.0.0.1")
                .port(port)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "amount", BigDecimal.ZERO,
                        "currency", "US",
                        "cardToken", "",
                        "idempotencyKey", ""))
                .post("/api/v1/payments/authorize");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(FailureClassifier.classify(
                        new AssertionError("expected 201 but was " + response.statusCode() + " Validation failed")))
                .isEqualTo(FailureCategory.INVALID_TEST_DATA);
    }

    private void assertOutage(Response first, Response second, String cardToken) {
        assertThat(first.statusCode()).isEqualTo(503);
        assertThat(second.statusCode()).isEqualTo(503);
        assertThat(first.asString()).contains("Fraud check unavailable");
        WIRE_MOCK.verify(2, postRequestedFor(urlEqualTo("/fraud/check"))
                .withRequestBody(matchingJsonPath("$.cardToken", equalTo(cardToken))));
        assertThat(FailureClassifier.classify(
                        new AssertionError("expected 201 but was " + first.statusCode() + " Service Unavailable")))
                .isEqualTo(FailureCategory.ENVIRONMENT_INFRA_TIMEOUT);
    }

    private Response authorize(String cardToken, String idempotencyKey) {
        return given()
                .baseUri("http://127.0.0.1")
                .port(port)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "amount", new BigDecimal("25.00"),
                        "currency", "USD",
                        "cardToken", cardToken,
                        "idempotencyKey", idempotencyKey))
                .post("/api/v1/payments/authorize");
    }

    private static void stub(com.github.tomakehurst.wiremock.client.MappingBuilder mapping) {
        synchronized (WIRE_MOCK) {
            WIRE_MOCK.stubFor(mapping);
        }
    }

    private static WireMockServer startWireMock() {
        WireMockServer server = new WireMockServer(
                WireMockConfiguration.wireMockConfig().bindAddress("127.0.0.1").dynamicPort());
        server.start();
        return server;
    }

    private static String uniqueToken() {
        return "tok_" + UUID.randomUUID();
    }
}
