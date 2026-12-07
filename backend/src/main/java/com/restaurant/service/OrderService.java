package com.restaurant.service;

import com.restaurant.domain.*;
import com.restaurant.dto.ApiDtos.MenuItemResponse;
import com.restaurant.dto.ApiDtos.OrderRequest;
import com.restaurant.dto.ApiDtos.OrderResponse;
import com.restaurant.repository.ChefRepository;
import com.restaurant.repository.CustomerRepository;
import com.restaurant.repository.OrderRepository;
import com.restaurant.repository.PaymentRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class OrderService {
    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final ChefRepository chefRepository;
    private final MenuService menuService;
    private final PaymentRepository paymentRepository;

    public OrderService(OrderRepository orderRepository, CustomerRepository customerRepository,
                       ChefRepository chefRepository, MenuService menuService,
                       PaymentRepository paymentRepository) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.chefRepository = chefRepository;
        this.menuService = menuService;
        this.paymentRepository = paymentRepository;
    }

    @Transactional
    public OrderResponse placeOrder(OrderRequest request) {
        if (request.orderType() == OrderType.DINE_IN && request.tableNumber() == null) {
            throw new IllegalArgumentException("tableNumber is required for DINE_IN orders");
        }
        if (request.orderType() == OrderType.TAKEAWAY && request.pickupTime() == null) {
            throw new IllegalArgumentException("pickupTime is required for TAKEAWAY orders");
        }
        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new NotFoundException("Customer " + request.customerId() + " was not found"));
        List<MenuItem> items = menuService.findItems(request.items());
        Order order = request.orderType() == OrderType.DINE_IN
                ? new DineInOrder(items, customer, request.tableNumber())
                : new TakeawayOrder(items, customer, request.pickupTime());
        Chef chef = chefRepository.findAll().stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("No chef is configured"));
        order.setChef(chef);
        Order saved = orderRepository.save(order);
        return toResponse(saved);
    }

    @Transactional
    public OrderResponse get(Long id) {
        return toResponse(orderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Order " + id + " was not found")));
    }

    @Transactional
    public OrderResponse updateStatus(Long id, OrderStatus status) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Order " + id + " was not found"));
        if (order.getStatus() == OrderStatus.PAID && status != OrderStatus.PAID) {
            throw new IllegalArgumentException("A paid order cannot be moved to another status");
        }
        if (status == OrderStatus.PAID && order.getStatus() != OrderStatus.PAID) {
            throw new IllegalArgumentException("An order can only become PAID through payment processing");
        }
        order.updateStatus(status);
        return toResponse(orderRepository.save(order));
    }

    @Transactional
    public void delete(Long id) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Order " + id + " was not found"));
        paymentRepository.findByOrderOrderID(id).ifPresent(payment -> {
            order.setPayment(null);
            paymentRepository.delete(payment);
        });
        paymentRepository.flush();
        orderRepository.delete(order);
    }

    @Transactional
    public List<OrderResponse> all() {
        return orderRepository.findAllByOrderByCreatedAtDesc().stream().map(this::toResponse).toList();
    }

    @Transactional
    public List<OrderResponse> readyForPayment() {
        return orderRepository.findByStatusOrderByCreatedAtAsc(OrderStatus.READY).stream()
                .map(this::toResponse).toList();
    }

    public Order requireOrder(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Order " + id + " was not found"));
    }

    public OrderResponse toResponse(Order order) {
        OrderType type = order instanceof DineInOrder ? OrderType.DINE_IN : OrderType.TAKEAWAY;
        Integer table = order instanceof DineInOrder dineIn ? dineIn.getTableNumber() : null;
        var pickup = order instanceof TakeawayOrder takeaway ? takeaway.getPickupTime() : null;
        List<MenuItemResponse> items = order.getItems().stream().map(menuService::toResponse).toList();
        return new OrderResponse(order.getOrderID(), type, order.getStatus(), order.calculateTotal(),
                table, pickup, order.getCreatedAt(), order.getCustomer().getCustomerID(),
                order.getCustomer().getName(), items);
    }
}
