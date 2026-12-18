package com.lab.payments.service;

import com.lab.payments.domain.Payment;
import com.lab.payments.domain.PaymentStatus;
import com.lab.payments.gateway.FraudCheckClient;
import com.lab.payments.gateway.FraudCheckRequest;
import com.lab.payments.gateway.FraudCheckResult;
import com.lab.payments.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Service;

@Service
public class PaymentService {

    private final PaymentRepository repository;
    private final FraudCheckClient fraudCheckClient;
    private final Clock clock;

    public PaymentService(PaymentRepository repository, FraudCheckClient fraudCheckClient, Clock clock) {
        this.repository = repository;
        this.fraudCheckClient = fraudCheckClient;
        this.clock = clock;
    }

    public Payment authorize(String idempotencyKey, BigDecimal amount, String currency, String cardToken) {
        if (repository.findByIdempotencyKey(idempotencyKey).isPresent()) {
            throw new DuplicateIdempotencyKeyException(idempotencyKey);
        }
        FraudCheckResult fraud = fraudCheckClient.check(new FraudCheckRequest(cardToken, amount, currency));
        Payment payment = new Payment(
                UUID.randomUUID().toString(),
                idempotencyKey,
                amount,
                currency,
                cardToken,
                fraud.approved() ? PaymentStatus.AUTHORIZED : PaymentStatus.DECLINED,
                clock.instant(),
                null);
        if (!repository.saveIfIdempotencyKeyAbsent(payment)) {
            throw new DuplicateIdempotencyKeyException(idempotencyKey);
        }
        return payment;
    }

    public Payment get(String transactionId) {
        return repository.findById(transactionId).orElseThrow(() -> new PaymentNotFoundException(transactionId));
    }

    public Payment refund(String transactionId) {
        AtomicBoolean alreadyRefunded = new AtomicBoolean(false);
        Payment updated = repository.update(transactionId, current -> {
            if (current.isRefunded()) {
                alreadyRefunded.set(true);
                return current;
            }
            return current.refund(clock.instant());
        }).orElseThrow(() -> new PaymentNotFoundException(transactionId));
        if (alreadyRefunded.get()) {
            throw new PaymentAlreadyRefundedException(transactionId);
        }
        return updated;
    }
}