package com.restaurant.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "restaurant_orders")
@org.hibernate.annotations.Check(constraints =
        "(status = 'CANCELLED' AND cancelled_at IS NOT NULL) OR (status <> 'CANCELLED' AND cancelled_at IS NULL)")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "order_type")
public abstract class Order {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long orderID;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20)")
    private OrderStatus status = OrderStatus.NEW;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @OneToMany(mappedBy = "order", fetch = FetchType.EAGER, cascade = {CascadeType.PERSIST, CascadeType.MERGE})
    @OrderBy("orderItemID ASC")
    private List<OrderItem> items = new ArrayList<>();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chef_id")
    private Chef chef;

    @OneToOne(mappedBy = "order", fetch = FetchType.LAZY)
    private Payment payment;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "tracking_code", nullable = false, unique = true, length = 24)
    private String trackingCode = UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();

    protected Order() {}

    protected Order(Customer customer) {
        this.customer = customer;
    }

    public BigDecimal calculateTotal() {
        total = items.stream().map(OrderItem::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return total;
    }

    public void addOrIncreaseItem(MenuItem menuItem, int quantity) {
        if (quantity <= 0) throw new IllegalArgumentException("Quantity must be positive");
        items.stream().filter(item -> item.getMenuItem().getItemID().equals(menuItem.getItemID()))
                .findFirst()
                .ifPresentOrElse(
                        item -> item.addQuantity(quantity),
                        () -> items.add(new OrderItem(this, menuItem, quantity)));
        calculateTotal();
    }

    public void startPreparation(Chef assignedChef) {
        if (status != OrderStatus.NEW) throw new IllegalArgumentException("Only a NEW order can be prepared");
        if (items.isEmpty()) throw new IllegalArgumentException("An order must contain at least one item before preparation");
        chef = assignedChef;
        status = OrderStatus.PREPARING;
    }

    public void markReady() {
        if (status != OrderStatus.PREPARING) throw new IllegalArgumentException("Only a PREPARING order can be marked READY");
        status = OrderStatus.READY;
    }

    public void cancel() {
        if (status != OrderStatus.NEW) throw new IllegalArgumentException("Only a NEW order can be cancelled");
        status = OrderStatus.CANCELLED;
        cancelledAt = LocalDateTime.now();
    }

    public void markPaid(BigDecimal authoritativeTotal) {
        if (status != OrderStatus.READY) throw new IllegalArgumentException("Only a READY order can be paid");
        total = authoritativeTotal;
        status = OrderStatus.PAID;
    }

    public Long getOrderID() { return orderID; }
    public OrderStatus getStatus() { return status; }
    public BigDecimal getTotal() { return total; }
    public List<OrderItem> getItems() { return items; }
    public Customer getCustomer() { return customer; }
    public Chef getChef() { return chef; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getCancelledAt() { return cancelledAt; }
    public Payment getPayment() { return payment; }
    public void setPayment(Payment payment) { this.payment = payment; }
    public String getTrackingCode() { return trackingCode; }
}
