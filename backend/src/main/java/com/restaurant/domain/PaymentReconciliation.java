package com.restaurant.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "payment_reconciliation")
public class PaymentReconciliation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long reconciliationID;

    @Column(nullable = false)
    private Long orderID;

    @Column(nullable = false)
    private String gatewayReference;

    @Column(nullable = false, length = 2000)
    private String failureReason;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private boolean resolved;

    protected PaymentReconciliation() {}

    public PaymentReconciliation(Long orderID, String gatewayReference, String failureReason) {
        this.orderID = orderID;
        this.gatewayReference = gatewayReference;
        this.failureReason = failureReason;
    }

    public Long getReconciliationID() { return reconciliationID; }
    public Long getOrderID() { return orderID; }
    public String getGatewayReference() { return gatewayReference; }
    public String getFailureReason() { return failureReason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public boolean isResolved() { return resolved; }
}
