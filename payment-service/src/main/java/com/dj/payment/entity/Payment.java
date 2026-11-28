package com.dj.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payments")
public class Payment {

    @Id
    private UUID paymentId;

    @Column(nullable = false, length = 20)
    private String accountId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private String merchant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Column(nullable = false, length = 64)
    private String correlationId;

    @Column(nullable = false)
    private Instant createdAt;

    protected Payment() {
        // JPA
    }

    public Payment(String accountId, BigDecimal amount, String currency, String merchant, String correlationId) {
        this.paymentId = UUID.randomUUID();
        this.accountId = accountId;
        this.amount = amount;
        this.currency = currency;
        this.merchant = merchant;
        this.correlationId = correlationId;
        this.status = PaymentStatus.INITIATED;
        this.createdAt = Instant.now();
    }

    public UUID getPaymentId() { return paymentId; }
    public String getAccountId() { return accountId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getMerchant() { return merchant; }
    public PaymentStatus getStatus() { return status; }
    public String getCorrelationId() { return correlationId; }
    public Instant getCreatedAt() { return createdAt; }
}
