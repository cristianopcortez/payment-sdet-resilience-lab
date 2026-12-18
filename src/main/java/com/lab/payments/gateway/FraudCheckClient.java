package com.lab.payments.gateway;

/** Outbound port to an external fraud-scoring service. Implementations must fail fast on network problems. */
public interface FraudCheckClient {

    /**
     * @throws FraudCheckUnavailableException on timeouts, connection errors or 5xx responses
     */
    FraudCheckResult check(FraudCheckRequest request);
}