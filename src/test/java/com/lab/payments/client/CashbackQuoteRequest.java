package com.lab.payments.client;

import java.math.BigDecimal;

/** Cashback quote request owned by the test client. */
public record CashbackQuoteRequest(BigDecimal amount) {}
