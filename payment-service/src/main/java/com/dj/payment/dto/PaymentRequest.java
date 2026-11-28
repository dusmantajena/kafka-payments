package com.dj.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

public record PaymentRequest(
        @NotBlank @Pattern(regexp = "ACC-\\d{4}", message = "must look like ACC-1234")
        String accountId,

        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 17, fraction = 2)
        BigDecimal amount,

        @NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be an ISO-4217 code, e.g. GBP")
        String currency,

        @NotBlank
        String merchant
) {
}
