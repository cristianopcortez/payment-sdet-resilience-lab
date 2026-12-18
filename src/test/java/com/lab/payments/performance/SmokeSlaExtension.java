package com.lab.payments.performance;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.extension.AfterTestExecutionCallback;
import org.junit.jupiter.api.extension.BeforeTestExecutionCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Fails a {@code @Tag("smoke")} test that exceeds {@value #DEFAULT_BUDGET_MS} ms after the class warm-up.
 * The first successful smoke test in each class is the warm-up sample and is not gated.
 * Override the budget with {@code -Dsmoke.sla.ms=...} when a slower agent is expected.
 */
public class SmokeSlaExtension implements BeforeTestExecutionCallback, AfterTestExecutionCallback {

    static final long DEFAULT_BUDGET_MS = 500L;
    static final String BUDGET_PROPERTY = "smoke.sla.ms";

    private static final ExtensionContext.Namespace NAMESPACE =
            ExtensionContext.Namespace.create(SmokeSlaExtension.class);
    private static final ConcurrentMap<String, Boolean> WARMED = new ConcurrentHashMap<>();
    private static final Set<String> OBSERVED = ConcurrentHashMap.newKeySet();

    @Override
    public void beforeTestExecution(ExtensionContext context) {
        if (!isSmoke(context)) {
            return;
        }
        context.getStore(NAMESPACE).put("start", System.nanoTime());
    }

    @Override
    public void afterTestExecution(ExtensionContext context) {
        if (!isSmoke(context)) {
            return;
        }
        Long start = context.getStore(NAMESPACE).get("start", Long.class);
        if (start == null || context.getExecutionException().isPresent()) {
            return;
        }
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        OBSERVED.add(context.getDisplayName());
        boolean warmUp = WARMED.putIfAbsent(context.getRequiredTestClass().getName(), Boolean.TRUE) == null;
        if (exceedsBudget(warmUp, elapsedMs, budgetMs())) {
            throw new AssertionError("smoke test exceeded latency budget of " + budgetMs()
                    + "ms after warm-up (actualMilliseconds=" + elapsedMs + ", test=" + context.getDisplayName() + ")");
        }
    }

    static boolean exceedsBudget(boolean warmUp, long elapsedMs, long budgetMs) {
        return !warmUp && elapsedMs > budgetMs;
    }

    static long budgetMs() {
        return Long.getLong(BUDGET_PROPERTY, DEFAULT_BUDGET_MS);
    }

    static Set<String> observedTests() {
        return Set.copyOf(OBSERVED);
    }

    private static boolean isSmoke(ExtensionContext context) {
        return context.getTags().contains("smoke");
    }
}
