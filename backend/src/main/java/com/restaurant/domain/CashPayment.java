package com.restaurant.domain;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import java.math.BigDecimal;

@Entity
@DiscriminatorValue("CASH")
public class CashPayment extends Payment {
    private BigDecimal cashReceived;

    protected CashPayment() {}
    public CashPayment(Order order, BigDecimal amount, BigDecimal cashReceived, Cashier cashier) {
        super(amount, order, cashier);
        this.cashReceived = cashReceived;
    }
    public BigDecimal getCashReceived() { return cashReceived; }
    public BigDecimal getChange() { return cashReceived.subtract(getAmount()); }
}
