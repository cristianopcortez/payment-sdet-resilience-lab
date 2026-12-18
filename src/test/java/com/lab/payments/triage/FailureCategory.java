package com.lab.payments.triage;

/** Structured bucket for a failed test, printed by {@link FailureTriageExtension}. */
public enum FailureCategory {
    BUSINESS_RULE_ASSERTION,
    CONTRACT_SCHEMA_MISMATCH,
    ENVIRONMENT_INFRA_TIMEOUT,
    INVALID_TEST_DATA,
    UNCLASSIFIED
}
