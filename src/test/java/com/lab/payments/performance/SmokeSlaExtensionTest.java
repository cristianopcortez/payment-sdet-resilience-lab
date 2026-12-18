package com.lab.payments.performance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ServiceLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.Extension;

class SmokeSlaExtensionTest {

    @Test
    void warmUpSampleIsNotGated() {
        assertThat(SmokeSlaExtension.exceedsBudget(true, 5_000, 500)).isFalse();
    }

    @Test
    void measuredTestWithinBudgetPasses() {
        assertThat(SmokeSlaExtension.exceedsBudget(false, 500, 500)).isFalse();
        assertThat(SmokeSlaExtension.exceedsBudget(false, 120, 500)).isFalse();
    }

    @Test
    void measuredTestOverBudgetFails() {
        assertThat(SmokeSlaExtension.exceedsBudget(false, 501, 500)).isTrue();
    }

    @Test
    void extensionIsRegisteredForAutoDetection() {
        boolean registered = ServiceLoader.load(Extension.class, SmokeSlaExtension.class.getClassLoader()).stream()
                .anyMatch(provider -> provider.type().equals(SmokeSlaExtension.class));
        assertThat(registered).isTrue();
    }
}
