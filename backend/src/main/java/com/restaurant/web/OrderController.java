package com.restaurant.web;

import com.restaurant.dto.ApiDtos.OrderRequest;
import com.restaurant.dto.ApiDtos.OrderResponse;
import com.restaurant.dto.ApiDtos.OrderStatusRequest;
import com.restaurant.dto.ApiDtos.AddOrderItemRequest;
import com.restaurant.dto.ApiDtos.CustomerCancellationRequest;
import com.restaurant.dto.ApiDtos.PublicTrackingResponse;
import com.restaurant.dto.ApiDtos.OrderItemResponse;
import com.restaurant.repository.OrderRepository;
import com.restaurant.service.NotFoundException;
import com.restaurant.domain.DineInOrder;
import com.restaurant.domain.TakeawayOrder;
import com.restaurant.service.KitchenQueueService;
import com.restaurant.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orderService;
    private final KitchenQueueService kitchenQueueService;
    private final OrderRepository orderRepository;
    public OrderController(OrderService orderService, KitchenQueueService kitchenQueueService,
                           OrderRepository orderRepository) {
        this.orderService = orderService;
        this.kitchenQueueService = kitchenQueueService;
        this.orderRepository = orderRepository;
    }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse place(@Valid @RequestBody OrderRequest request) {
        OrderResponse order = orderService.placeOrder(request);
        kitchenQueueService.enqueue(order.orderId());
        return order;
    }
    @GetMapping
    public List<OrderResponse> all() { return orderService.all(); }
    @GetMapping("/{id}")
    public OrderResponse get(@PathVariable Long id) { return orderService.get(id); }

    @GetMapping("/{id}/track")
    public PublicTrackingResponse track(@PathVariable Long id, @RequestParam String code) {
        com.restaurant.domain.Order order = orderRepository.findByOrderIDAndTrackingCode(id, code.trim().toUpperCase())
                .orElseThrow(() -> new NotFoundException("Order tracking information was not found"));
        Integer table = order instanceof DineInOrder dineIn ? dineIn.getTableNumber() : null;
        java.time.LocalDateTime pickup = order instanceof TakeawayOrder takeaway ? takeaway.getPickupAt() : null;
        com.restaurant.domain.OrderType type = order instanceof DineInOrder
                ? com.restaurant.domain.OrderType.DINE_IN : com.restaurant.domain.OrderType.TAKEAWAY;
        List<OrderItemResponse> items = order.getItems().stream()
                .map(item -> new OrderItemResponse(item.getMenuItem().getItemID(),
                        item.getItemNameSnapshot(), item.getUnitPrice(), item.getQuantity(), item.getLineTotal()))
                .toList();
        return new PublicTrackingResponse(order.getOrderID(), type, order.getStatus(), order.getTotal(),
                table, pickup, order.getCreatedAt(), items);
    }

    @PostMapping("/{id}/items")
    public OrderResponse addOrUpdateItem(@PathVariable Long id, @Valid @RequestBody AddOrderItemRequest request) {
        return orderService.addOrUpdateItem(id, request);
    }

    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(@PathVariable Long id, @Valid @RequestBody CustomerCancellationRequest request) {
        OrderResponse cancelled = orderService.cancelByCustomer(id, request.customerId(), request.trackingCode());
        kitchenQueueService.remove(id);
        return cancelled;
    }

    @PutMapping("/{id}/status")
    public OrderResponse updateStatus(@PathVariable Long id, @Valid @RequestBody OrderStatusRequest request) {
        OrderResponse updated = orderService.updateStatus(id, request.status());
        if (updated.status() == com.restaurant.domain.OrderStatus.CANCELLED) kitchenQueueService.remove(id);
        return updated;
    }

    @DeleteMapping("/{id}")
    public OrderResponse archive(@PathVariable Long id) {
        OrderResponse archived = orderService.archiveNewOrder(id);
        kitchenQueueService.remove(id);
        return archived;
    }
}
