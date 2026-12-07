package com.restaurant.domain;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

@Entity
@DiscriminatorValue("CARD")
public class CardPayment extends Payment {
    private String cardNumber;

    protected CardPayment() {}
    public CardPayment(Order order, String cardNumber, Cashier cashier) {
        super(order.getTotal(), order, cashier);
        this.cardNumber = mask(cardNumber);
    }
    public String getCardNumber() { return cardNumber; }

    private String mask(String number) {
        return "****" + number.substring(number.length() - 4);
    }
}
