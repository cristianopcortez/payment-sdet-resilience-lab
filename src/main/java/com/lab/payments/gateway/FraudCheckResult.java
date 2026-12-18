package com.lab.payments.gateway;

public record FraudCheckResult(boolean approved, int score) {}