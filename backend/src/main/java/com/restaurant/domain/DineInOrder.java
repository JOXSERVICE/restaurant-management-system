package com.restaurant.domain;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.validation.constraints.Positive;
import java.util.List;

@Entity
@DiscriminatorValue("DINE_IN")
public class DineInOrder extends Order {
    @Positive
    private Integer tableNumber;

    protected DineInOrder() {}
    public DineInOrder(List<MenuItem> items, Customer customer, Integer tableNumber) {
        super(items, customer);
        this.tableNumber = tableNumber;
    }
    public Integer getTableNumber() { return tableNumber; }
}
