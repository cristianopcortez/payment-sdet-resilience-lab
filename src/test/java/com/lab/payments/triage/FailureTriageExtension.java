package com.lab.payments.triage;

import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestExecutionExceptionHandler;
import org.junit.jupiter.api.extension.TestWatcher;

/**
 * Classifies a failed test and prints a single structured triage line.
 * The original failure is rethrown, with the summary attached as a suppressed exception
 * so it stays visible in the JUnit/Gradle report.
 */
public class FailureTriageExtension implements TestWatcher, TestExecutionExceptionHandler {

    static final ExtensionContext.Namespace NAMESPACE =
            ExtensionContext.Namespace.create(FailureTriageExtension.class);
    private static final String TRIAGED = "triaged";

    @Override
    public void handleTestExecutionException(ExtensionContext context, Throwable throwable) throws Throwable {
        triage(context, throwable);
        throw throwable;
    }

    @Override
    public void testFailed(ExtensionContext context, Throwable cause) {
        triage(context, cause);
    }

    private void triage(ExtensionContext context, Throwable failure) {
        ExtensionContext.Store store = context.getStore(NAMESPACE);
        if (store.get(TRIAGED, Boolean.class) != null) {
            return;
        }
        store.put(TRIAGED, Boolean.TRUE);

        FailureCategory category = FailureClassifier.classify(failure);
        String summary = "FAILURE_TRIAGE category=%s test=\"%s\" id=\"%s\" exception=%s message=\"%s\""
                .formatted(
                        category,
                        context.getDisplayName(),
                        context.getUniqueId(),
                        failure.getClass().getName(),
                        oneLine(failure.getMessage()));
        System.out.println(summary);
        failure.addSuppressed(new TriageSummary(summary));
    }

    private static String oneLine(String message) {
        if (message == null) {
            return "";
        }
        String flat = message.replace('\r', ' ').replace('\n', ' ').replace('"', '\'').trim();
        return flat.length() > 300 ? flat.substring(0, 300) + "..." : flat;
    }

    /** Carries the triage line on the original failure without replacing it. */
    public static final class TriageSummary extends RuntimeException {
        public TriageSummary(String message) {
            super(message);
        }
    }
}
