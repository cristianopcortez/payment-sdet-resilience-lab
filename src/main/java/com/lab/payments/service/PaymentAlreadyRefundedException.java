package com.lab.payments.service;

public class PaymentAlreadyRefundedException extends RuntimeException {
    public PaymentAlreadyRefundedException(String id) {
        super("Payment already refunded: " + id);
    }
}