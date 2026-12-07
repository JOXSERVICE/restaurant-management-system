package com.restaurant.service;

import com.restaurant.domain.Order;
import com.restaurant.domain.OrderStatus;
import com.restaurant.domain.Chef;
import com.restaurant.dto.ApiDtos.OrderResponse;
import com.restaurant.repository.ChefRepository;
import com.restaurant.repository.OrderRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

@Service
public class KitchenQueueService {
    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final ChefRepository chefRepository;
    private final Queue<Long> kitchenQueue = new ArrayDeque<>();

    public KitchenQueueService(OrderRepository orderRepository, OrderService orderService,
                                ChefRepository chefRepository) {
        this.orderRepository = orderRepository;
        this.orderService = orderService;
        this.chefRepository = chefRepository;
    }

    @PostConstruct
    public synchronized void rebuildFromDatabase() {
        kitchenQueue.clear();
        orderRepository.findByStatusInOrderByCreatedAtAsc(
                List.of(OrderStatus.NEW, OrderStatus.PREPARING))
                .forEach(order -> kitchenQueue.add(order.getOrderID()));
    }

    public synchronized void enqueue(Long orderId) {
        if (!kitchenQueue.contains(orderId)) kitchenQueue.add(orderId);
    }

    public synchronized void remove(Long orderId) {
        kitchenQueue.remove(orderId);
    }

    @Transactional
    public synchronized List<OrderResponse> viewOrders() {
        return kitchenQueue.stream()
                .map(orderRepository::findById)
                .flatMap(java.util.Optional::stream)
                .filter(order -> order.getStatus() == OrderStatus.NEW || order.getStatus() == OrderStatus.PREPARING)
                .map(orderService::toResponse)
                .toList();
    }

    @Transactional
    public synchronized OrderResponse prepare(Long id, Long chefId) {
        Order order = orderService.requireOrderForUpdate(id);
        Chef chef = chefRepository.findById(chefId)
                .orElseThrow(() -> new NotFoundException("Chef " + chefId + " was not found"));
        order.startPreparation(chef);
        enqueue(id);
        return orderService.toResponse(orderRepository.save(order));
    }

    @Transactional
    public synchronized OrderResponse ready(Long id) {
        Order order = orderService.requireOrderForUpdate(id);
        order.markReady();
        kitchenQueue.remove(id);
        return orderService.toResponse(orderRepository.save(order));
    }
}
