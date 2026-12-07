package com.restaurant.domain;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;

@Entity
public class Chef {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long chefID;

    @NotBlank
    private String name;

    protected Chef() {}
    public Chef(String name) { this.name = name; }
    public Long getChefID() { return chefID; }
    public String getName() { return name; }
}
