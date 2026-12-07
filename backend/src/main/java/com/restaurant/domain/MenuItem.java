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

    @Column(length = 1000)
    private String description;

    @DecimalMin("0.01")
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "is_available")
    private Boolean available = true;

    @Column(name = "is_active")
    private Boolean active = true;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "menu_id")
    private Menu menu;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_manager_id")
    private Manager createdByManager;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "last_modified_by_manager_id")
    private Manager lastModifiedByManager;

    protected MenuItem() {}

    public MenuItem(String name, String description, BigDecimal price, Menu menu, Manager manager) {
        this.name = name;
        this.description = description;
        this.price = price;
        this.menu = menu;
        this.createdByManager = manager;
    }

    public Long getItemID() { return itemID; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public BigDecimal getPrice() { return price; }
    public boolean isAvailable() { return Boolean.TRUE.equals(available); }
    public boolean isActive() { return Boolean.TRUE.equals(active); }
    public Menu getMenu() { return menu; }
    public Manager getCreatedByManager() { return createdByManager; }
    public Manager getLastModifiedByManager() { return lastModifiedByManager; }
    public void setMenu(Menu menu) { this.menu = menu; }

    public void update(String name, String description, BigDecimal price, boolean available, Manager manager) {
        this.name = name;
        this.description = description;
        this.price = price;
        this.available = available;
        this.lastModifiedByManager = manager;
    }

    public void setInitialAvailability(boolean available) { this.available = available; }

    public void backfillLegacyOwnerAndAvailability(Manager defaultManager) {
        if (createdByManager == null) createdByManager = defaultManager;
        if (available == null) available = true;
        if (active == null) active = true;
    }

    public void setAvailability(boolean available, Manager manager) {
        this.available = available;
        this.lastModifiedByManager = manager;
    }

    public void deactivate(Manager manager) {
        this.active = false;
        this.available = false;
        this.lastModifiedByManager = manager;
    }
}
