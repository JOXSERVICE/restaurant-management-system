package com.restaurant.service;

import java.math.BigDecimal;

public interface CardPaymentGateway {
    GatewayApproval authorize(Long orderId, BigDecimal amount, String cardLast4);
    void voidAuthorization(String gatewayReference);

    record GatewayApproval(String gatewayReference) {}
}
