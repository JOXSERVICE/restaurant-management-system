package com.restaurant.web;

import com.restaurant.dto.ApiDtos.OrderResponse;
import com.restaurant.dto.ApiDtos.ChefAssignmentRequest;
import com.restaurant.service.KitchenQueueService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/chef/orders")
public class ChefController {
    private final KitchenQueueService kitchenQueueService;
    public ChefController(KitchenQueueService kitchenQueueService) { this.kitchenQueueService = kitchenQueueService; }
    @GetMapping
    public List<OrderResponse> queue() { return kitchenQueueService.viewOrders(); }
    @PutMapping("/{id}/prepare")
    public OrderResponse prepare(@PathVariable Long id, @Valid @RequestBody ChefAssignmentRequest request) {
        return kitchenQueueService.prepare(id, request.chefId());
    }
    @PutMapping("/{id}/ready")
    public OrderResponse ready(@PathVariable Long id) { return kitchenQueueService.ready(id); }
}
