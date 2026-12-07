package com.restaurant.domain;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;

@Entity
public class Cashier {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long cashierID;

    @NotBlank
    private String name;

    protected Cashier() {}
    public Cashier(String name) { this.name = name; }
    public Long getCashierID() { return cashierID; }
    public String getName() { return name; }
}
