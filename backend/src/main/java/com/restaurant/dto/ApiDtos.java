package com.restaurant.dto;

import com.restaurant.domain.OrderStatus;
import com.restaurant.domain.OrderType;
import com.restaurant.domain.PaymentMethod;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public final class ApiDtos {
    private ApiDtos() {}

    public record MenuItemResponse(Long itemID, String name, BigDecimal price) {}
    public record CustomerResponse(Long customerID, String name) {}
    public record OrderRequest(
            @NotNull Long customerId,
            @NotNull OrderType orderType,
            @NotEmpty List<@NotNull @Positive Long> items,
            @Positive Integer tableNumber,
            LocalTime pickupTime) {}
    public record OrderStatusRequest(@NotNull OrderStatus status) {}
    public record OrderResponse(
            Long orderId, OrderType orderType, OrderStatus status, BigDecimal total,
            Integer tableNumber, LocalTime pickupTime, LocalDateTime createdAt,
            Long customerId, String customerName, List<MenuItemResponse> items) {}
    public record PaymentRequest(
            @NotNull @Positive Long orderId,
            @NotNull PaymentMethod method,
            @DecimalMin(value = "0.01") BigDecimal cashReceived,
            @Pattern(regexp = "\\d{12,19}", message = "Card number must contain 12 to 19 digits") String cardNumber) {}
    public record PaymentRequestCommand(@NotNull @Positive Long orderId) {}
    public record PaymentRequestConfirmation(Long orderId, OrderStatus status, BigDecimal total) {}
    public record PaymentResponse(
            Long paymentId, Long orderId, PaymentMethod method, BigDecimal amount,
            BigDecimal cashReceived, BigDecimal change, String cardNumber, LocalDateTime paidAt) {}
    public record ReceiptResponse(
            Long paymentId, Long orderId, String customerName, String orderType,
            List<MenuItemResponse> items, BigDecimal total, String paymentMethod,
            BigDecimal cashReceived, BigDecimal change, String cardNumber, LocalDateTime paidAt) {}
    public record ErrorResponse(String message) {}
}
