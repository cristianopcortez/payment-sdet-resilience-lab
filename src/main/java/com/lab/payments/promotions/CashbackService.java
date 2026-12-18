package com.lab.payments.promotions;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.ZonedDateTime;
import org.springframework.stereotype.Service;

@Service
public class CashbackService {

    private final CashbackProperties props;
    private final Clock clock;

    public CashbackService(CashbackProperties props, Clock clock) {
        this.props = props;
        this.clock = clock;
    }

    public CashbackOffer calculate(BigDecimal amount) {
        if (!props.enabled()) {
            throw new PromotionUnavailableException("Cashback campaign is not active");
        }
        DayOfWeek day = ZonedDateTime.now(clock).getDayOfWeek();
        boolean weekend = day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
        BigDecimal rate = weekend ? props.weekendRate() : props.weekdayRate();
        BigDecimal cashback = amount.multiply(rate).setScale(2, RoundingMode.HALF_UP).min(props.maxCashback());
        return new CashbackOffer(cashback, rate, weekend ? "WEEKEND_BOOST" : "STANDARD");
    }

    public record CashbackOffer(BigDecimal cashback, BigDecimal rate, String rule) {}
}