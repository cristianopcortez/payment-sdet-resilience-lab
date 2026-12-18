package com.lab.payments.client;

import static io.restassured.RestAssured.given;

import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.util.UUID;

/**
 * Endpoint object for the payment API. Paths, JSON headers, and the request id live here
 * so tests never hardcode URLs or raw JSON.
 */
public final class PaymentApiClient {

    private final int port;

    public PaymentApiClient(int port) {
        this.port = port;
    }

    public Response authorize(PaymentRequest request) {
        return given().spec(json()).body(request).post("/api/v1/payments/authorize");
    }

    public Response getPayment(String transactionId) {
        return given().spec(json()).get("/api/v1/payments/{transactionId}", transactionId);
    }

    public Response refund(String transactionId) {
        return given().spec(json()).post("/api/v1/payments/{transactionId}/refund", transactionId);
    }

    public String transactionId(Response response) {
        return response.jsonPath().getString("transactionId");
    }

    private RequestSpecification json() {
        return new RequestSpecBuilder()
                .setBaseUri("http://127.0.0.1")
                .setPort(port)
                .setContentType(ContentType.JSON)
                .setAccept(ContentType.JSON)
                .addHeader("X-Request-Id", UUID.randomUUID().toString())
                .build();
    }
}
