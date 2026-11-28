package com.dj.payment.exception;

public class CurrencyMismatchException extends RuntimeException {
    public CurrencyMismatchException(String accountCurrency, String requestCurrency) {
        super("Account currency is " + accountCurrency + " but payment currency is " + requestCurrency);
    }
}
