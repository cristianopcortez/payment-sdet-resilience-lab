package com.lab.payments.client;

import static io.restassured.RestAssured.given;

import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.math.BigDecimal;
import java.util.UUID;

/** Endpoint object for promotional cashback. The path and JSON headers live here. */
public final class PromotionApiClient {

    private final int port;

    public PromotionApiClient(int port) {
        this.port = port;
    }

    public Response cashback(BigDecimal amount) {
        return given().spec(json()).body(new CashbackQuoteRequest(amount)).post("/api/v1/promotions/cashback");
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
