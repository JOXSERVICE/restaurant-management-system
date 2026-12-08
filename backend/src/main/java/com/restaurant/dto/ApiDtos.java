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
            Long createdByManagerID, Long lastModifiedByManagerID,
            Long categoryID, String categoryName, String imageUrl, String thumbnailUrl,
            java.util.Set<com.restaurant.domain.MenuItemTag> tags,
            java.util.Set<String> allergens, Integer prepTimeMinutes, Integer calories,
            boolean chefsPick, boolean todaysSpecial, int sortOrder,
            Integer dailyLimit, int soldTodayCount, com.restaurant.domain.MenuItemStatus status) {}
    public record CustomerResponse(Long customerID, String name) {}
    public record ChefResponse(Long chefID, String name) {}
    public record ManagerResponse(Long managerID, String name) {}
    public record MenuResponse(Long menuID) {}
    public record OrderItemRequest(@NotNull @Positive Long itemId, @NotNull @Positive Integer quantity) {}
    public record OrderItemResponse(
            Long itemID, String itemNameSnapshot, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {}
    public record OrderRequest(
            Long customerId,
            @NotNull OrderType orderType,
            @NotEmpty List<@Valid OrderItemRequest> items,
            @Positive Integer tableNumber,
            LocalDateTime pickupAt,
            @Size(max = 80) String customerName) {}
    public record AddOrderItemRequest(@NotNull @Positive Long itemId, @NotNull @Positive Integer quantity) {}
    public record CustomerCancellationRequest(
            @NotNull @Positive Long customerId,
            @Size(min = 16, max = 24) String trackingCode) {
        public CustomerCancellationRequest(Long customerId) {
            this(customerId, null);
        }
    }
    public record ChefAssignmentRequest(@NotNull @Positive Long chefId) {}
    public record OrderStatusRequest(@NotNull OrderStatus status) {}
    public record OrderResponse(
            Long orderId, OrderType orderType, OrderStatus status, BigDecimal total,
            Integer tableNumber, LocalDateTime pickupAt, LocalDateTime createdAt, LocalDateTime cancelledAt,
            Long customerId, String customerName, Long chefId, List<OrderItemResponse> items,
            String trackingCode) {}
    public record MenuItemRequest(
            @NotBlank String name, @NotBlank @Size(max = 1000) String description,
            @Size(max = 2048) String imageUrl,
            @NotNull @DecimalMin("0.01") BigDecimal price,
            @NotNull Boolean available, @NotNull @Positive Long menuId,
            @NotNull @Positive Long managerId) {}
    public record MenuItemDeleteResponse(Long itemID, boolean deleted, String message) {}
    public record MenuImageUploadResponse(String url) {}
    public record AiChatHistoryMessage(
            @NotBlank @Pattern(regexp = "user|assistant") String role,
            @NotBlank @Size(max = 2000) String text) {}
    public record AiMenuItemContext(
            @NotBlank @Size(max = 160) String name,
            @NotNull @DecimalMin("0.00") BigDecimal price,
            @Size(max = 1000) String description,
            boolean available) {}
    public record AiCartItemContext(
            @NotBlank @Size(max = 160) String name,
            @Positive int quantity,
            @NotNull @DecimalMin("0.00") BigDecimal unitPrice) {}
    public record AiActiveOrderContext(
            @Positive Long orderId,
            @NotBlank @Size(max = 30) String status,
            @Size(max = 20) String orderType,
            @DecimalMin("0.00") BigDecimal total) {}
    public record AiChatPageContext(
            @Size(max = 100) List<@NotNull @Valid AiMenuItemContext> menuItems,
            @Size(max = 50) List<@NotNull @Valid AiCartItemContext> cartItems,
            @DecimalMin("0.00") BigDecimal cartTotal,
            @Size(max = 20) String orderType,
            @Valid AiActiveOrderContext activeOrder) {}
    public record AiChatRequest(
            @NotBlank @Size(max = 2000) String message,
            @Size(max = 8) List<@NotNull @Valid AiChatHistoryMessage> history,
            @Valid AiChatPageContext pageContext) {}
    public record AiChatResponse(String reply, boolean fallback) {}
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

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
    public record LoginResponse(String accessToken, String username, String role, LocalDateTime lastLoginAt) {}
    public record StaffUserResponse(Long userID, String username, String role, boolean enabled, LocalDateTime lastLoginAt) {}
    public record PublicTrackingResponse(
            Long orderId, OrderType orderType, OrderStatus status, BigDecimal total,
            Integer tableNumber, LocalDateTime pickupAt, LocalDateTime createdAt,
            List<OrderItemResponse> items) {}
}
