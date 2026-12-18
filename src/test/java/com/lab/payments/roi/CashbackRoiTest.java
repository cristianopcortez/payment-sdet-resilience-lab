package com.lab.payments.roi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lab.payments.promotions.CashbackController;
import com.lab.payments.promotions.CashbackProperties;
import com.lab.payments.promotions.CashbackService;
import com.lab.payments.promotions.PromotionUnavailableException;
import com.lab.payments.web.GlobalExceptionHandler;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * ROI for the volatile cashback module. {@link CashbackService} is constructed with a fixed
 * {@link Clock} and an explicit feature flag. These tests do not boot Spring Boot, open a socket,
 * or call WireMock. Weekday versus weekend rates, the cashback cap, and the disabled campaign
 * (HTTP 503) stay deterministic and finish in milliseconds. That is the return on not covering
 * this module with a full end-to-end flow, which would be slow, calendar-dependent, and easy to flake.
 */
@Tag("regression")
class CashbackRoiTest {

    private static final Instant FRIDAY = Instant.parse("2026-12-18T15:00:00Z");
    private static final Instant SATURDAY = Instant.parse("2026-12-19T15:00:00Z");
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void weekdayUsesTheStandardRate() {
        var offer = service(FRIDAY, true).calculate(new BigDecimal("100.00"));

        assertThat(offer.cashback()).isEqualByComparingTo("2.00");
        assertThat(offer.rate()).isEqualByComparingTo("0.02");
        assertThat(offer.rule()).isEqualTo("STANDARD");
    }

    @Test
    void weekendUsesTheBoostedRate() {
        var offer = service(SATURDAY, true).calculate(new BigDecimal("100.00"));

        assertThat(offer.cashback()).isEqualByComparingTo("5.00");
        assertThat(offer.rate()).isEqualByComparingTo("0.05");
        assertThat(offer.rule()).isEqualTo("WEEKEND_BOOST");
    }

    @Test
    void cashbackIsCapped() {
        var offer = service(SATURDAY, true).calculate(new BigDecimal("2000.00"));

        assertThat(offer.cashback()).isEqualByComparingTo("50.00");
        assertThat(offer.rule()).isEqualTo("WEEKEND_BOOST");
    }

    @Test
    void disabledCampaignDoesNotQuote() {
        assertThatThrownBy(() -> service(FRIDAY, false).calculate(new BigDecimal("100.00")))
                .isInstanceOf(PromotionUnavailableException.class)
                .hasMessageContaining("not active");
    }

    @Test
    void endpointReturnsTheWeekdayQuote() throws Exception {
        MockMvc mvc = endpoint(FRIDAY, true);

        mvc.perform(post("/api/v1/promotions/cashback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new CashbackController.CashbackRequest(new BigDecimal("100.00")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cashback").value(2.00))
                .andExpect(jsonPath("$.rule").value("STANDARD"));
    }

    @Test
    void endpointReturns503WhenTheCampaignIsDisabled() throws Exception {
        MockMvc mvc = endpoint(FRIDAY, false);

        mvc.perform(post("/api/v1/promotions/cashback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new CashbackController.CashbackRequest(new BigDecimal("100.00")))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("Cashback campaign is not active"));
    }

    private static CashbackService service(Instant instant, boolean enabled) {
        return new CashbackService(rules(enabled), Clock.fixed(instant, ZoneOffset.UTC));
    }

    private static MockMvc endpoint(Instant instant, boolean enabled) {
        return MockMvcBuilders.standaloneSetup(new CashbackController(service(instant, enabled)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private static CashbackProperties rules(boolean enabled) {
        return new CashbackProperties(enabled, new BigDecimal("0.02"), new BigDecimal("0.05"), new BigDecimal("50.00"));
    }
}
