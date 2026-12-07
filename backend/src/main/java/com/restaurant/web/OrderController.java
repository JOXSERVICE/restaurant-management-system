package com.restaurant.web;

import com.restaurant.dto.ApiDtos.OrderRequest;
import com.restaurant.dto.ApiDtos.OrderResponse;
import com.restaurant.dto.ApiDtos.OrderStatusRequest;
import com.restaurant.dto.ApiDtos.AddOrderItemRequest;
import com.restaurant.dto.ApiDtos.CustomerCancellationRequest;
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
    public OrderController(OrderService orderService, KitchenQueueService kitchenQueueService) {
        this.orderService = orderService;
        this.kitchenQueueService = kitchenQueueService;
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

    @PostMapping("/{id}/items")
    public OrderResponse addOrUpdateItem(@PathVariable Long id, @Valid @RequestBody AddOrderItemRequest request) {
        return orderService.addOrUpdateItem(id, request);
    }

    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(@PathVariable Long id, @Valid @RequestBody CustomerCancellationRequest request) {
        OrderResponse cancelled = orderService.cancelByCustomer(id, request.customerId());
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
