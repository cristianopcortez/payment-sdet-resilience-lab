package com.lab.payments.support;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.lab.payments.client.PaymentApiClient;
import com.lab.payments.client.PaymentRequest;
import com.lab.payments.client.PromotionApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * One Spring Boot application and one WireMock server for every integration test class.
 * A low-priority stub approves every card. Fault stubs use a higher priority and are token-specific.
 * Every integration test holds {@code @ResourceLock("wiremock")} so stub edits never overlap in-flight calls.
 * Timeout and 5xx tests declare the same lock explicitly.
 */
@ResourceLock("wiremock")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class BaseIntegrationTest {

    protected static final WireMockServer WIRE_MOCK = startWireMock();

    @LocalServerPort
    private int port;

    private PaymentApiClient payments;
    private PromotionApiClient promotions;

    @DynamicPropertySource
    static void fraudBaseUrl(DynamicPropertyRegistry registry) {
        registry.add("fraud-check.base-url", () -> "http://127.0.0.1:" + WIRE_MOCK.port());
    }

    @BeforeEach
    void setUpClients() {
        payments = new PaymentApiClient(port);
        promotions = new PromotionApiClient(port);
    }

    protected PaymentApiClient payments() {
        return payments;
    }

    protected PromotionApiClient promotions() {
        return promotions;
    }

    protected void stubApproved(String cardToken) {
        stub(post(urlEqualTo("/fraud/check"))
                .withRequestBody(matchingJsonPath("$.cardToken", equalTo(cardToken)))
                .willReturn(okJson("{\"approved\":true,\"score\":7}")));
    }

    protected void stubFraudStatus(String cardToken, int status) {
        stub(post(urlEqualTo("/fraud/check"))
                .atPriority(1)
                .withRequestBody(matchingJsonPath("$.cardToken", equalTo(cardToken)))
                .willReturn(aResponse().withStatus(status).withHeader("Content-Type", "application/json")
                        .withBody("{\"error\":\"fraud-down\"}")));
    }

    protected void stubFraudDelay(String cardToken, int delayMs) {
        stub(post(urlEqualTo("/fraud/check"))
                .atPriority(1)
                .withRequestBody(matchingJsonPath("$.cardToken", equalTo(cardToken)))
                .willReturn(okJson("{\"approved\":true,\"score\":1}").withFixedDelay(delayMs)));
    }

    protected void verifyFraudCalls(String cardToken, int count) {
        WIRE_MOCK.verify(count, postRequestedFor(urlEqualTo("/fraud/check"))
                .withRequestBody(matchingJsonPath("$.cardToken", equalTo(cardToken))));
    }

    private static void stub(MappingBuilder mapping) {
        synchronized (WIRE_MOCK) {
            WIRE_MOCK.stubFor(mapping);
        }
    }

    private static WireMockServer startWireMock() {
        WireMockServer server = new WireMockServer(
                WireMockConfiguration.wireMockConfig().bindAddress("127.0.0.1").dynamicPort());
        server.start();
        server.stubFor(post(urlEqualTo("/fraud/check"))
                .atPriority(10)
                .willReturn(okJson("{\"approved\":true,\"score\":7}")));
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
        return server;
    }
}
