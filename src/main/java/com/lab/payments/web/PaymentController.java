package com.lab.payments.web;

import com.lab.payments.domain.Payment;
import com.lab.payments.service.PaymentService;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping("/authorize")
    public ResponseEntity<PaymentResponse> authorize(@Valid @RequestBody AuthorizeRequest request) {
        Payment p = service.authorize(request.idempotencyKey(), request.amount(), request.currency(), request.cardToken());
        return ResponseEntity.created(URI.create("/api/v1/payments/" + p.transactionId())).body(PaymentResponse.from(p));
    }

    @GetMapping("/{transactionId}")
    public PaymentResponse get(@PathVariable String transactionId) {
        return PaymentResponse.from(service.get(transactionId));
    }

    @PostMapping("/{transactionId}/refund")
    public PaymentResponse refund(@PathVariable String transactionId) {
        return PaymentResponse.from(service.refund(transactionId));
    }
}