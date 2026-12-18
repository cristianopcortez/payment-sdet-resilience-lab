package com.lab.payments.promotions;

public class PromotionUnavailableException extends RuntimeException {
    public PromotionUnavailableException(String message) {
        super(message);
    }
}