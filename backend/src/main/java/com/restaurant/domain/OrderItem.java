package com.restaurant.domain;

import jakarta.persistence.*;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

@Entity
@Table(name = "order_items", uniqueConstraints =
        @UniqueConstraint(name = "uk_order_item_order_menu_item", columnNames = {"order_id", "item_id"}))
@org.hibernate.annotations.Check(constraints = "quantity > 0")
public class OrderItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long orderItemID;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    private MenuItem menuItem;

    @Positive
    @Column(nullable = false)
    private int quantity;

    @Column(name = "item_name_snapshot", nullable = false)
    private String itemNameSnapshot;

    @Column(name = "unit_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;

    protected OrderItem() {}

    public OrderItem(Order order, MenuItem menuItem, int quantity) {
        this.order = order;
        this.menuItem = menuItem;
        this.quantity = quantity;
        this.itemNameSnapshot = menuItem.getName();
        this.unitPrice = menuItem.getPrice();
    }

    public Long getOrderItemID() { return orderItemID; }
    public Order getOrder() { return order; }
    public MenuItem getMenuItem() { return menuItem; }
    public int getQuantity() { return quantity; }
    public String getItemNameSnapshot() { return itemNameSnapshot; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getLineTotal() { return unitPrice.multiply(BigDecimal.valueOf(quantity)); }

    public void addQuantity(int additionalQuantity) {
        if (additionalQuantity <= 0) throw new IllegalArgumentException("Quantity must be positive");
        quantity += additionalQuantity;
    }
}
