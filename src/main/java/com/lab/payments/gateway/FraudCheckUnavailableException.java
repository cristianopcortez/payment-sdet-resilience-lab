package com.lab.payments.gateway;

public class FraudCheckUnavailableException extends RuntimeException {

    public FraudCheckUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}