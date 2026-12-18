package com.lab.payments.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.SocketTimeoutException;
import java.util.ServiceLoader;
import net.javacrumbs.jsonunit.assertj.JsonAssertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.Extension;
import org.junit.jupiter.api.extension.ExtensionContext;

class FailureTriageExtensionTest {

    @Test
    void classifiesBusinessRuleAssertions() {
        assertThat(FailureClassifier.classify(new AssertionError("expected 200 but was 422 already refunded")))
                .isEqualTo(FailureCategory.BUSINESS_RULE_ASSERTION);
        assertThat(FailureClassifier.classify(new AssertionError("duplicate idempotency key")))
                .isEqualTo(FailureCategory.BUSINESS_RULE_ASSERTION);
    }

    @Test
    void classifiesJsonUnitMismatchAsContractDrift() {
        Throwable thrown = org.assertj.core.api.Assertions.catchThrowable(() ->
                JsonAssertions.assertThatJson("{\"status\":\"DECLINED\"}").isEqualTo("{\"status\":\"AUTHORIZED\"}"));

        assertThat(thrown).isInstanceOf(AssertionError.class);
        assertThat(FailureClassifier.classify(thrown)).isEqualTo(FailureCategory.CONTRACT_SCHEMA_MISMATCH);
    }

    @Test
    void classifiesFraudTimeoutAndServiceUnavailableAsInfrastructure() {
        assertThat(FailureClassifier.classify(new SocketTimeoutException("Read timed out")))
                .isEqualTo(FailureCategory.ENVIRONMENT_INFRA_TIMEOUT);
        assertThat(FailureClassifier.classify(new AssertionError("expected 201 but was 503 Service Unavailable")))
                .isEqualTo(FailureCategory.ENVIRONMENT_INFRA_TIMEOUT);
        assertThat(FailureClassifier.classify(new AssertionError("expected: 201\n but was: 503")))
                .isEqualTo(FailureCategory.ENVIRONMENT_INFRA_TIMEOUT);
        assertThat(FailureClassifier.classify(new IllegalStateException("Fraud check unavailable, payment not processed")))
                .isEqualTo(FailureCategory.ENVIRONMENT_INFRA_TIMEOUT);
    }

    @Test
    void classifiesBadRequestAsInvalidTestData() {
        assertThat(FailureClassifier.classify(new AssertionError("expected 201 but was 400 Validation failed")))
                .isEqualTo(FailureCategory.INVALID_TEST_DATA);
    }

    @Test
    void leavesProgrammingErrorsUnclassified() {
        assertThat(FailureClassifier.classify(new NullPointerException("cardToken"))).isEqualTo(FailureCategory.UNCLASSIFIED);
    }

    @Test
    void latencyBudgetWordingIsNotTreatedAsAnHttp500() {
        assertThat(FailureClassifier.classify(new AssertionError("smoke latency budget of 500ms was exceeded")))
                .isEqualTo(FailureCategory.BUSINESS_RULE_ASSERTION);
    }

    @Test
    void handlerPrintsSummaryAndRethrowsTheOriginalFailure() {
        FailureTriageExtension extension = new FailureTriageExtension();
        ExtensionContext context = mock(ExtensionContext.class);
        ExtensionContext.Store store = mock(ExtensionContext.Store.class);
        when(context.getDisplayName()).thenReturn("authorize during outage");
        when(context.getUniqueId()).thenReturn("[test:timeout]");
        when(context.getStore(any())).thenReturn(store);

        AssertionError failure = new AssertionError("expected 201 but was 503 Service Unavailable");
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream original = System.out;
        System.setOut(new PrintStream(captured));
        try {
            assertThatThrownBy(() -> extension.handleTestExecutionException(context, failure)).isSameAs(failure);
        } finally {
            System.setOut(original);
        }

        assertThat(captured.toString())
                .contains("FAILURE_TRIAGE")
                .contains("ENVIRONMENT_INFRA_TIMEOUT")
                .contains("authorize during outage");
        assertThat(failure.getSuppressed())
                .anyMatch(suppressed -> suppressed.getMessage().contains("ENVIRONMENT_INFRA_TIMEOUT"));
    }

    @Test
    void extensionIsRegisteredForAutoDetection() {
        boolean registered = ServiceLoader.load(Extension.class, FailureTriageExtension.class.getClassLoader()).stream()
                .anyMatch(provider -> provider.type().equals(FailureTriageExtension.class));
        assertThat(registered).isTrue();
    }
}
