package com.lab.payments.web;

import com.lab.payments.gateway.FraudCheckUnavailableException;
import com.lab.payments.promotions.PromotionUnavailableException;
import com.lab.payments.service.DuplicateIdempotencyKeyException;
import com.lab.payments.service.PaymentAlreadyRefundedException;
import com.lab.payments.service.PaymentNotFoundException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException e) {
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "Validation failed");
        List<String> errors = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .sorted()
                .toList();
        pd.setProperty("errors", errors);
        return pd;
    }

    @ExceptionHandler(DuplicateIdempotencyKeyException.class)
    ProblemDetail duplicate(DuplicateIdempotencyKeyException e) {
        return problem(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(PaymentNotFoundException.class)
    ProblemDetail notFound(PaymentNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(PaymentAlreadyRefundedException.class)
    ProblemDetail alreadyRefunded(PaymentAlreadyRefundedException e) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
    }

    @ExceptionHandler(FraudCheckUnavailableException.class)
    ProblemDetail fraudUnavailable(FraudCheckUnavailableException e) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Fraud check unavailable, payment not processed");
    }

    @ExceptionHandler(PromotionUnavailableException.class)
    ProblemDetail promotionUnavailable(PromotionUnavailableException e) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }

    private static ProblemDetail problem(HttpStatus status, String detail) {
        return ProblemDetail.forStatusAndDetail(status, detail);
    }
}