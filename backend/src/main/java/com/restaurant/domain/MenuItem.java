package com.restaurant.domain;

import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;

@Entity
public class MenuItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long itemID;

    @NotBlank
    private String name;

    @DecimalMin("0.01")
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "menu_id")
    private Menu menu;

    protected MenuItem() {}

    public MenuItem(String name, BigDecimal price) {
        this.name = name;
        this.price = price;
    }

    public Long getItemID() { return itemID; }
    public String getName() { return name; }
    public BigDecimal getPrice() { return price; }
    public void setMenu(Menu menu) { this.menu = menu; }
}
