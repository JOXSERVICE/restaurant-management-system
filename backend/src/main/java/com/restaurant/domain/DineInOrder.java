package com.restaurant.domain;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.validation.constraints.Positive;
@Entity
@DiscriminatorValue("DINE_IN")
public class DineInOrder extends Order {
    @Positive
    private Integer tableNumber;

    protected DineInOrder() {}
    public DineInOrder(Customer customer, Integer tableNumber) {
        super(customer);
        this.tableNumber = tableNumber;
    }
    public Integer getTableNumber() { return tableNumber; }
}
