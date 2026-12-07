package com.restaurant.domain;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import java.time.LocalTime;
import java.util.List;

@Entity
@DiscriminatorValue("TAKEAWAY")
public class TakeawayOrder extends Order {
    private LocalTime pickupTime;

    protected TakeawayOrder() {}
    public TakeawayOrder(List<MenuItem> items, Customer customer, LocalTime pickupTime) {
        super(items, customer);
        this.pickupTime = pickupTime;
    }
    public LocalTime getPickupTime() { return pickupTime; }
}
