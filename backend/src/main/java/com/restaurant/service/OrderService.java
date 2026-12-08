package com.restaurant.service;

import com.restaurant.domain.*;
import com.restaurant.dto.ApiDtos.OrderItemRequest;
import com.restaurant.dto.ApiDtos.OrderItemResponse;
import com.restaurant.dto.ApiDtos.OrderRequest;
import com.restaurant.dto.ApiDtos.OrderResponse;
import com.restaurant.dto.ApiDtos.AddOrderItemRequest;
import com.restaurant.repository.CustomerRepository;
import com.restaurant.repository.OrderRepository;
import com.restaurant.repository.PaymentRepository;
import com.restaurant.repository.MenuRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class OrderService {
    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final MenuService menuService;
    private final PaymentRepository paymentRepository;
    private final MenuRepository menuRepository;

    public OrderService(OrderRepository orderRepository, CustomerRepository customerRepository,
                       MenuService menuService,
                       PaymentRepository paymentRepository,
                       MenuRepository menuRepository) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.menuService = menuService;
        this.paymentRepository = paymentRepository;
        this.menuRepository = menuRepository;
    }

    @Transactional
    public OrderResponse placeOrder(OrderRequest request) {
        if (request.orderType() == OrderType.DINE_IN && (request.tableNumber() == null || request.tableNumber() <= 0)) {
            throw new IllegalArgumentException("A positive tableNumber is required for DINE_IN orders");
        }
        if (request.orderType() == OrderType.TAKEAWAY && request.pickupAt() == null) {
            throw new IllegalArgumentException("pickupAt is required for TAKEAWAY orders");
        }
        Customer customer;
        if (request.customerId() != null) {
            customer = customerRepository.findById(request.customerId())
                    .orElseThrow(() -> new NotFoundException("Customer " + request.customerId() + " was not found"));
        } else {
            String guestName = request.customerName() == null || request.customerName().isBlank()
                    ? "Guest" : request.customerName().trim();
            customer = customerRepository.findByNameIgnoreCase(guestName)
                    .orElseGet(() -> customerRepository.save(
                            new Customer(guestName, menuRepository.findAll().stream().findFirst()
                                    .orElseThrow(() -> new IllegalStateException("No menu configured")))));
        }
        Order order = request.orderType() == OrderType.DINE_IN
                ? new DineInOrder(customer, request.tableNumber())
                : new TakeawayOrder(customer, request.pickupAt());
        mergeRequestedItems(order, request.items());
        if (order.getItems().isEmpty()) throw new IllegalArgumentException("An order must contain at least one menu item");
        Order saved = orderRepository.save(order);
        return toResponse(saved);
    }

    @Transactional
    public OrderResponse addOrUpdateItem(Long id, AddOrderItemRequest request) {
        Order order = requireOrderForUpdate(id);
        if (order.getStatus() != OrderStatus.NEW) {
            throw new IllegalArgumentException("Items can only be modified while an order is NEW");
        }
        order.addOrIncreaseItem(menuService.findAvailableItem(request.itemId()), request.quantity());
        return toResponse(orderRepository.save(order));
    }

    @Transactional
    public OrderResponse get(Long id) {
        return toResponse(orderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Order " + id + " was not found")));
    }

    @Transactional
    public OrderResponse updateStatus(Long id, OrderStatus status) {
        if (status == OrderStatus.CANCELLED) return archiveNewOrder(id);
        Order order = requireOrderForUpdate(id);
        if (order.getStatus() == status) return toResponse(order);
        throw new IllegalArgumentException("Order status changes must use the customer cancellation, chef, or payment workflow");
    }

    @Transactional
    public OrderResponse archiveNewOrder(Long id) {
        Order order = requireOrderForUpdate(id);
        if (paymentRepository.existsByOrderOrderID(id)) {
            throw new IllegalArgumentException("An order with a payment record cannot be deleted or cancelled");
        }
        order.cancel();
        return toResponse(orderRepository.save(order));
    }

    @Transactional
    public OrderResponse cancelByCustomer(Long id, Long customerId, String trackingCode) {
        Order order = requireOrderForUpdate(id);
        if (customerId == null || !order.getCustomer().getCustomerID().equals(customerId)
                || (trackingCode != null
                && !trackingCode.trim().equalsIgnoreCase(order.getTrackingCode()))) {
            throw new NotFoundException("Order " + id + " was not found for this customer");
        }
        if (!order.getCustomer().getCustomerID().equals(customerId)) {
            throw new NotFoundException("Order " + id + " was not found for this customer");
        }
        if (paymentRepository.existsByOrderOrderID(id)) {
            throw new IllegalArgumentException("An order with a payment record cannot be cancelled");
        }
        order.cancel();
        return toResponse(orderRepository.save(order));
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

    public Order requireOrderForUpdate(Long id) {
        return orderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Order " + id + " was not found"));
    }

    public OrderResponse toResponse(Order order) {
        OrderType type = order instanceof DineInOrder ? OrderType.DINE_IN : OrderType.TAKEAWAY;
        Integer table = order instanceof DineInOrder dineIn ? dineIn.getTableNumber() : null;
        var pickup = order instanceof TakeawayOrder takeaway ? takeaway.getPickupAt() : null;
        List<OrderItemResponse> items = order.getItems().stream()
                .map(item -> new OrderItemResponse(item.getMenuItem().getItemID(), item.getItemNameSnapshot(),
                        item.getUnitPrice(), item.getQuantity(), item.getLineTotal())).toList();
        return new OrderResponse(order.getOrderID(), type, order.getStatus(), order.getTotal(),
                table, pickup, order.getCreatedAt(), order.getCancelledAt(), order.getCustomer().getCustomerID(),
                order.getCustomer().getName(), order.getChef() == null ? null : order.getChef().getChefID(), items,
                order.getTrackingCode());
    }

    private void mergeRequestedItems(Order order, List<OrderItemRequest> requestedItems) {
        Map<Long, Integer> quantitiesByItem = new LinkedHashMap<>();
        for (OrderItemRequest item : requestedItems) {
            quantitiesByItem.merge(item.itemId(), item.quantity(), Integer::sum);
        }
        quantitiesByItem.forEach((itemId, quantity) ->
                order.addOrIncreaseItem(menuService.findAvailableItem(itemId), quantity));
    }
}
