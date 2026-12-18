package com.lab.payments.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.lab.payments.client.PaymentRequest;
import io.restassured.response.Response;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Same idempotency key, many threads: the atomic repository admits exactly one payment. */
@Tag("regression")
class IdempotentAuthorizationConcurrencyTest extends BaseIntegrationTest {

    @Test
    void concurrentAuthorizationsWithOneKeyYieldASingleCreatedPayment() throws Exception {
        String idempotencyKey = UUID.randomUUID().toString();
        String cardToken = "tok_" + UUID.randomUUID();
        PaymentRequest request = PaymentRequestBuilder.aPayment()
                .amount(new BigDecimal("15.00"))
                .currency("BRL")
                .cardToken(cardToken)
                .idempotencyKey(idempotencyKey)
                .build();
        stubApproved(cardToken);

        int threads = 12;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CopyOnWriteArrayList<Integer> codes = new CopyOnWriteArrayList<>();
        CopyOnWriteArrayList<String> createdIds = new CopyOnWriteArrayList<>();

        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                ready.countDown();
                assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
                Response response = payments().authorize(request);
                codes.add(response.statusCode());
                if (response.statusCode() == 201) {
                    createdIds.add(payments().transactionId(response));
                }
                return null;
            });
        }

        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();

        assertThat(codes).hasSize(threads);
        assertThat(codes.stream().filter(code -> code == 201).count()).isEqualTo(1);
        assertThat(codes.stream().filter(code -> code == 409).count()).isEqualTo(threads - 1);
        assertThat(createdIds).hasSize(1);
        assertThat(payments().getPayment(createdIds.getFirst()).statusCode()).isEqualTo(200);
    }
}
