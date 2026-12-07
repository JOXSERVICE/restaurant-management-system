package com.restaurant.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "payment", uniqueConstraints = @UniqueConstraint(name = "uk_payment_order_id", columnNames = "order_id"))
@org.hibernate.annotations.Check(constraints =
        "(payment_method = 'CARD' AND gateway_reference IS NOT NULL AND card_last4 IS NOT NULL) OR payment_method = 'CASH'")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "payment_method")
public abstract class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long paymentID;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cashier_id", nullable = false)
    private Cashier cashier;

    @Column(nullable = false)
    private LocalDateTime paidAt = LocalDateTime.now();

    protected Payment() {}
    protected Payment(BigDecimal amount, Order order, Cashier cashier) {
        this.amount = amount;
        this.order = order;
        this.cashier = cashier;
    }
    public Long getPaymentID() { return paymentID; }
    public BigDecimal getAmount() { return amount; }
    public Order getOrder() { return order; }
    public Cashier getCashier() { return cashier; }
    public LocalDateTime getPaidAt() { return paidAt; }
}
