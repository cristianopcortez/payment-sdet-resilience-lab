package com.lab.payments.repository;

import com.lab.payments.domain.Payment;
import java.util.Optional;
import java.util.function.UnaryOperator;

public interface PaymentRepository {

    /** Atomically stores the payment unless its idempotency key is already taken. */
    boolean saveIfIdempotencyKeyAbsent(Payment payment);

    Optional<Payment> findById(String transactionId);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    /** Atomically applies the update to an existing payment; empty if it does not exist. */
    Optional<Payment> update(String transactionId, UnaryOperator<Payment> updater);
}