package com.restaurant.web;

import com.restaurant.dto.ApiDtos.OrderRequest;
import com.restaurant.dto.ApiDtos.OrderResponse;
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
}
