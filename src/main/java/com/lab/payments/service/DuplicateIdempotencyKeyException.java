package com.lab.payments.service;

public class DuplicateIdempotencyKeyException extends RuntimeException {
    public DuplicateIdempotencyKeyException(String key) {
        super("Idempotency key already used: " + key);
    }
}