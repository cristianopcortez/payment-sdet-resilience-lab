package com.lab.payments.repository;

import com.lab.payments.domain.Payment;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.UnaryOperator;
import org.springframework.stereotype.Repository;

@Repository
public class InMemoryPaymentRepository implements PaymentRepository {

    private final ConcurrentMap<String, Payment> payments = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, String> idempotencyIndex = new ConcurrentHashMap<>();

    @Override
    public boolean saveIfIdempotencyKeyAbsent(Payment payment) {
        payments.put(payment.transactionId(), payment);
        String previous = idempotencyIndex.putIfAbsent(payment.idempotencyKey(), payment.transactionId());
        if (previous != null) {
            payments.remove(payment.transactionId());
            return false;
        }
        return true;
    }

    @Override
    public Optional<Payment> findById(String transactionId) {
        return Optional.ofNullable(payments.get(transactionId));
    }

    @Override
    public Optional<Payment> findByIdempotencyKey(String idempotencyKey) {
        return Optional.ofNullable(idempotencyIndex.get(idempotencyKey)).map(payments::get);
    }

    @Override
    public Optional<Payment> update(String transactionId, UnaryOperator<Payment> updater) {
        return Optional.ofNullable(payments.computeIfPresent(transactionId, (id, current) -> updater.apply(current)));
    }
}