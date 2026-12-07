package com.restaurant.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@DiscriminatorValue("TAKEAWAY")
public class TakeawayOrder extends Order {
    @Column(name = "pickup_at")
    private LocalDateTime pickupAt;

    protected TakeawayOrder() {}
    public TakeawayOrder(Customer customer, LocalDateTime pickupAt) {
        super(customer);
        this.pickupAt = pickupAt;
    }
    public LocalDateTime getPickupAt() { return pickupAt; }
}
