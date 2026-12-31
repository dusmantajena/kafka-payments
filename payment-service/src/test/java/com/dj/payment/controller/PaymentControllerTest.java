package com.dj.payment.controller;

import com.dj.payment.dto.PaymentResponse;
import com.dj.payment.entity.PaymentStatus;
import com.dj.payment.exception.GlobalExceptionHandler;
import com.dj.payment.exception.InsufficientFundsException;
import com.dj.payment.exception.PaymentNotFoundException;
import com.dj.payment.filter.CorrelationIdFilter;
import com.dj.payment.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    private static final UUID PAYMENT_ID = UUID.fromString("5b1d0c7e-8f2a-4c1b-9e6d-2a7f4b8c9d10");
    private static final String CORRELATION_ID = "corr-1";
    private static final String VALID_BODY = """
            {"accountId":"ACC-1001","amount":25.50,"currency":"GBP","merchant":"Test Merchant"}
            """;

    @Mock
    private PaymentService paymentService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new PaymentController(paymentService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new CorrelationIdFilter())
                .build();
    }

    @Test
    void acceptsPaymentAndKeepsTheCorrelationId() throws Exception {
        when(paymentService.initiate(any(), eq(CORRELATION_ID))).thenReturn(response());

        mvc.perform(post("/payments")
                        .header(CorrelationIdFilter.HEADER, CORRELATION_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "http://localhost/payments/" + PAYMENT_ID))
                .andExpect(header().string(CorrelationIdFilter.HEADER, CORRELATION_ID))
                .andExpect(jsonPath("$.paymentId").value(PAYMENT_ID.toString()))
                .andExpect(jsonPath("$.status").value("INITIATED"));
    }

    @Test
    void createsCorrelationIdWhenNoneIsSent() throws Exception {
        when(paymentService.initiate(any(), anyString())).thenReturn(response());

        mvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isAccepted())
                .andExpect(header().exists(CorrelationIdFilter.HEADER));
    }

    @Test
    void returns400WithEveryInvalidField() throws Exception {
        mvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accountId":"1001","amount":0,"currency":"gbp","merchant":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.accountId").exists())
                .andExpect(jsonPath("$.errors.amount").exists())
                .andExpect(jsonPath("$.errors.currency").exists())
                .andExpect(jsonPath("$.errors.merchant").exists());

        verifyNoInteractions(paymentService);
    }

    @Test
    void returns422WhenFundsAreInsufficient() throws Exception {
        when(paymentService.initiate(any(), anyString()))
                .thenThrow(new InsufficientFundsException("ACC-1001", new BigDecimal("25.50")));

        mvc.perform(post("/payments")
                        .header(CorrelationIdFilter.HEADER, CORRELATION_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.title").value("Insufficient Funds"));
    }

    @Test
    void returnsPayment() throws Exception {
        when(paymentService.get(PAYMENT_ID)).thenReturn(response());

        mvc.perform(get("/payments/{id}", PAYMENT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value("ACC-1001"));
    }

    @Test
    void returns404WhenPaymentIsUnknown() throws Exception {
        when(paymentService.get(PAYMENT_ID)).thenThrow(new PaymentNotFoundException(PAYMENT_ID));

        mvc.perform(get("/payments/{id}", PAYMENT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Not Found"));
    }

    private static PaymentResponse response() {
        return new PaymentResponse(PAYMENT_ID, "ACC-1001", new BigDecimal("25.50"), "GBP", "Test Merchant",
                PaymentStatus.INITIATED, CORRELATION_ID, Instant.parse("2026-01-01T10:00:00Z"));
    }
}
