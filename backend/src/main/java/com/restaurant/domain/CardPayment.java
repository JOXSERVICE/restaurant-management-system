package com.restaurant.domain;

import jakarta.persistence.*;

@Entity
@DiscriminatorValue("CARD")
public class CardPayment extends Payment {
    @Column(name = "gateway_reference")
    private String gatewayReference;

    @Column(name = "card_last4", length = 4)
    private String cardLast4;

    protected CardPayment() {}
    public CardPayment(Order order, java.math.BigDecimal amount, String gatewayReference,
                       String cardLast4, Cashier cashier) {
        super(amount, order, cashier);
        this.gatewayReference = gatewayReference;
        this.cardLast4 = cardLast4;
    }
    public String getGatewayReference() { return gatewayReference; }
    public String getCardLast4() { return cardLast4; }
}
