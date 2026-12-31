package com.dj.notification.gateway;

import com.dj.notification.event.PaymentEvent;
import com.dj.notification.exception.GatewayException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MockSmsGatewayTest {

    private static final String ALWAYS_FAIL_MERCHANT = "SMS-DOWN";

    @Test
    void sendsWhenThereAreNoTransientFailures() {
        MockSmsGateway gateway = new MockSmsGateway(0.0, ALWAYS_FAIL_MERCHANT);

        assertThatCode(() -> gateway.send(paymentTo("Test Merchant"), "message")).doesNotThrowAnyException();
    }

    @Test
    void failsWithTimeoutOnTransientFailure() {
        MockSmsGateway gateway = new MockSmsGateway(1.0, ALWAYS_FAIL_MERCHANT);

        assertThatThrownBy(() -> gateway.send(paymentTo("Test Merchant"), "message"))
                .isInstanceOf(GatewayException.class)
                .hasMessage("SMS provider timeout");
    }

    @Test
    void alwaysFailsForTheConfiguredMerchant() {
        MockSmsGateway gateway = new MockSmsGateway(0.0, ALWAYS_FAIL_MERCHANT);

        assertThatThrownBy(() -> gateway.send(paymentTo("sms-down Store"), "message"))
                .isInstanceOf(GatewayException.class)
                .hasMessage("SMS provider unavailable");
    }

    private static PaymentEvent paymentTo(String merchant) {
        return new PaymentEvent(UUID.randomUUID(), "ACC-1001", new BigDecimal("10.00"), "GBP", merchant,
                "APPROVED", Instant.parse("2026-01-01T10:00:00Z"), null, 1L);
    }
}
