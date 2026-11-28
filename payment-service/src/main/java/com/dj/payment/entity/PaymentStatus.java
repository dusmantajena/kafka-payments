package com.dj.payment.entity;

public enum PaymentStatus {
    INITIATED,   // Phase 1: funds reserved, event published
    APPROVED,    // Phase 2: cleared by fraud-service
    FLAGGED      // Phase 2: held by fraud-service
}
