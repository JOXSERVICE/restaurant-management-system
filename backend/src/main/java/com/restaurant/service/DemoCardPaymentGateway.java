package com.restaurant.service;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
@Profile("!prod")
public class DemoCardPaymentGateway implements CardPaymentGateway {
    @Override
    public GatewayApproval authorize(Long orderId, BigDecimal amount, String cardLast4) {
        return new GatewayApproval("DEMO-" + UUID.randomUUID());
    }

    @Override
    public void voidAuthorization(String gatewayReference) {
    }
}
