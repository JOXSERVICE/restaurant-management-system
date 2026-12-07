package com.restaurant.service;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@Profile("prod")
public class UnconfiguredCardPaymentGateway implements CardPaymentGateway {
    @Override
    public GatewayApproval authorize(Long orderId, BigDecimal amount, String cardLast4) {
        throw new IllegalStateException("A production card payment gateway must be configured before accepting card payments");
    }

    @Override
    public void voidAuthorization(String gatewayReference) {
        throw new IllegalStateException("A production card payment gateway must be configured to reverse authorizations");
    }
}
