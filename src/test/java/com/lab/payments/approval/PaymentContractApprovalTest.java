package com.lab.payments.approval;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;

import com.lab.payments.client.PaymentRequest;
import com.lab.payments.support.BaseIntegrationTest;
import com.lab.payments.support.PaymentRequestBuilder;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Golden-master checks for the payment JSON. Dynamic identity and timestamps are ignored;
 * amount, currency, and status are locked.
 */
@Tag("contract")
class PaymentContractApprovalTest extends BaseIntegrationTest {

    @Test
    void authorizedPaymentMatchesTheGoldenMaster() throws IOException {
        PaymentRequest request = PaymentRequestBuilder.aPayment()
                .amount(new BigDecimal("125.50"))
                .currency("EUR")
                .build();
        stubApproved(request.cardToken());

        var created = payments().authorize(request);
        assertThat(created.statusCode()).isEqualTo(201);
        assertThatJson(created.asString())
                .whenIgnoringPaths("transactionId", "createdAt", "refundedAt")
                .isEqualTo(golden("payment-authorized.json"));
    }

    @Test
    void refundedPaymentMatchesTheGoldenMaster() throws IOException {
        PaymentRequest request = PaymentRequestBuilder.aPayment()
                .amount(new BigDecimal("125.50"))
                .currency("EUR")
                .build();
        stubApproved(request.cardToken());

        var created = payments().authorize(request);
        assertThat(created.statusCode()).isEqualTo(201);
        var refunded = payments().refund(payments().transactionId(created));
        assertThat(refunded.statusCode()).isEqualTo(200);
        assertThatJson(refunded.asString())
                .whenIgnoringPaths("transactionId", "createdAt", "refundedAt")
                .isEqualTo(golden("payment-refunded.json"));
    }

    private static String golden(String name) throws IOException {
        try (var in = PaymentContractApprovalTest.class.getResourceAsStream("/approval/" + name)) {
            if (in == null) {
                throw new IllegalStateException("Missing golden master: " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
