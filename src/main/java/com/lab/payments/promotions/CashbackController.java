package com.lab.payments.promotions;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/promotions")
public class CashbackController {

    private final CashbackService service;

    public CashbackController(CashbackService service) {
        this.service = service;
    }

    @PostMapping("/cashback")
    public CashbackService.CashbackOffer cashback(@Valid @RequestBody CashbackRequest request) {
        return service.calculate(request.amount());
    }

    public record CashbackRequest(@NotNull @DecimalMin(value = "0.00", inclusive = false) BigDecimal amount) {}
}