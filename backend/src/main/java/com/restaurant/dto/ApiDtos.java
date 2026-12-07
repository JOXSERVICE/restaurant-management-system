package com.restaurant.dto;

import com.restaurant.domain.OrderStatus;
import com.restaurant.domain.OrderType;
import com.restaurant.domain.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class ApiDtos {
    private ApiDtos() {}

    public record MenuItemResponse(
            Long itemID, String name, String description, BigDecimal price,
            boolean available, boolean active, Long menuID,
            Long createdByManagerID, Long lastModifiedByManagerID) {}
    public record CustomerResponse(Long customerID, String name) {}
    public record ChefResponse(Long chefID, String name) {}
    public record ManagerResponse(Long managerID, String name) {}
    public record MenuResponse(Long menuID) {}
    public record OrderItemRequest(@NotNull @Positive Long itemId, @NotNull @Positive Integer quantity) {}
    public record OrderItemResponse(
            Long itemID, String itemNameSnapshot, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {}
    public record OrderRequest(
            @NotNull Long customerId,
            @NotNull OrderType orderType,
            @NotEmpty List<@Valid OrderItemRequest> items,
            @Positive Integer tableNumber,
            LocalDateTime pickupAt) {}
    public record AddOrderItemRequest(@NotNull @Positive Long itemId, @NotNull @Positive Integer quantity) {}
    public record CustomerCancellationRequest(@NotNull @Positive Long customerId) {}
    public record ChefAssignmentRequest(@NotNull @Positive Long chefId) {}
    public record OrderStatusRequest(@NotNull OrderStatus status) {}
    public record OrderResponse(
            Long orderId, OrderType orderType, OrderStatus status, BigDecimal total,
            Integer tableNumber, LocalDateTime pickupAt, LocalDateTime createdAt, LocalDateTime cancelledAt,
            Long customerId, String customerName, Long chefId, List<OrderItemResponse> items) {}
    public record MenuItemRequest(
            @NotBlank String name, String description, @NotNull @DecimalMin("0.01") BigDecimal price,
            @NotNull Boolean available, @NotNull @Positive Long menuId,
            @NotNull @Positive Long managerId) {}
    public record MenuItemAvailabilityRequest(
            @NotNull Boolean available, @NotNull @Positive Long managerId) {}
    public record PaymentRequest(
            @NotNull @Positive Long orderId,
            @NotNull PaymentMethod method,
            @DecimalMin(value = "0.01") BigDecimal cashReceived,
            @Pattern(regexp = "\\d{4}", message = "Card last four must contain exactly four digits") String cardLast4) {}
    public record PaymentRequestCommand(@NotNull @Positive Long orderId) {}
    public record PaymentRequestConfirmation(Long orderId, OrderStatus status, BigDecimal total) {}
    public record PaymentResponse(
            Long paymentId, Long orderId, PaymentMethod method, BigDecimal amount,
            BigDecimal cashReceived, BigDecimal change, String gatewayReference,
            String cardLast4, LocalDateTime paidAt) {}
    public record ReceiptResponse(
            Long paymentId, Long orderId, String customerName, String orderType,
            List<OrderItemResponse> items, BigDecimal total, String paymentMethod,
            BigDecimal cashReceived, BigDecimal change, String gatewayReference,
            String cardLast4, LocalDateTime paidAt) {}
    public record ErrorResponse(String message) {}
}
