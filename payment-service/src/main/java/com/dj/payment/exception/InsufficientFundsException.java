package com.dj.payment.exception;

import java.math.BigDecimal;

public class InsufficientFundsException extends RuntimeException {
    public InsufficientFundsException(String accountId, BigDecimal amount) {
        super("Insufficient funds in " + accountId + " for amount " + amount);
    }
}
