package com.lab.payments.triage;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.regex.Pattern;

/**
 * Maps a thrown failure onto a single {@link FailureCategory}.
 * Precedence is contract, then infrastructure, then invalid test data, then business assertions.
 * HTTP status detection requires an explicit status phrase so values such as {@code 500ms} stay unrelated.
 */
public final class FailureClassifier {

    private static final Pattern SERVER_ERROR = Pattern.compile(
            "(?i)(\\bhttp\\s+|\\bstatus(\\s+code)?\\s*:?\\s*|\\bwas\\s*:?\\s*)(500|502|503|504)\\b");
    private static final Pattern BAD_REQUEST = Pattern.compile(
            "(?i)(\\bhttp\\s+400\\b|\\bstatus(\\s+code)?\\s*:?\\s*400\\b|\\bwas\\s*:?\\s*400\\b|validation failed|bad request)");

    private FailureClassifier() {}

    public static FailureCategory classify(Throwable failure) {
        if (failure == null) {
            return FailureCategory.UNCLASSIFIED;
        }
        if (signalsContract(failure)) {
            return FailureCategory.CONTRACT_SCHEMA_MISMATCH;
        }
        if (signalsInfrastructure(failure)) {
            return FailureCategory.ENVIRONMENT_INFRA_TIMEOUT;
        }
        if (signalsInvalidTestData(failure)) {
            return FailureCategory.INVALID_TEST_DATA;
        }
        if (signalsBusinessRule(failure)) {
            return FailureCategory.BUSINESS_RULE_ASSERTION;
        }
        return FailureCategory.UNCLASSIFIED;
    }

    private static boolean signalsContract(Throwable failure) {
        Throwable current = failure;
        while (current != null) {
            String type = current.getClass().getName().toLowerCase();
            String message = String.valueOf(current.getMessage()).toLowerCase();
            if (type.contains("jsonunit")
                    || message.contains("jsonunit")
                    || message.contains("json documents are different")
                    || message.contains("schema")) {
                return true;
            }
            for (StackTraceElement frame : current.getStackTrace()) {
                if (frame.getClassName().toLowerCase().contains("jsonunit")) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean signalsInfrastructure(Throwable failure) {
        Throwable current = failure;
        while (current != null) {
            if (current instanceof SocketTimeoutException || current instanceof ConnectException) {
                return true;
            }
            String type = current.getClass().getName().toLowerCase();
            String message = String.valueOf(current.getMessage()).toLowerCase();
            if (type.contains("timeout")
                    || message.contains("timed out")
                    || message.contains("timeout")
                    || message.contains("service unavailable")
                    || message.contains("fraud check unavailable")
                    || message.contains("gateway timeout")
                    || message.contains("bad gateway")
                    || message.contains("internal server error")
                    || SERVER_ERROR.matcher(message).find()) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean signalsInvalidTestData(Throwable failure) {
        Throwable current = failure;
        while (current != null) {
            if (BAD_REQUEST.matcher(String.valueOf(current.getMessage())).find()) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean signalsBusinessRule(Throwable failure) {
        Throwable current = failure;
        while (current != null) {
            if (current instanceof AssertionError) {
                return true;
            }
            String message = String.valueOf(current.getMessage()).toLowerCase();
            if (message.contains("already refunded") || message.contains("idempotency") || message.contains("conflict")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
