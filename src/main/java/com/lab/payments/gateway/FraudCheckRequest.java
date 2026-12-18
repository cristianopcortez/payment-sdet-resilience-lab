package com.lab.payments.gateway;

import java.math.BigDecimal;

public record FraudCheckRequest(String cardToken, BigDecimal amount, String currency) {}