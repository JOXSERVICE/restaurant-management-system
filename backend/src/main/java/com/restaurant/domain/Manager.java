package com.restaurant.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.validation.constraints.NotBlank;

@Entity
public class Manager {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long managerID;

    @NotBlank
    private String name;

    protected Manager() {}

    public Manager(String name) {
        this.name = name;
    }

    public Long getManagerID() { return managerID; }
    public String getName() { return name; }
}
