package com.restaurant.service;

import com.restaurant.domain.*;
import com.restaurant.dto.ApiDtos.*;
import com.restaurant.repository.OrderRepository;
import com.restaurant.repository.PaymentRepository;
import com.restaurant.repository.CashierRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

@Service
public class PaymentService {
    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final MenuService menuService;
    private final CashierRepository cashierRepository;

    public PaymentService(PaymentRepository paymentRepository, OrderRepository orderRepository, MenuService menuService,
                          CashierRepository cashierRepository) {
        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
        this.menuService = menuService;
        this.cashierRepository = cashierRepository;
    }

    @Transactional
    public PaymentResponse process(PaymentRequest request) {
        Order order = orderRepository.findById(request.orderId())
                .orElseThrow(() -> new NotFoundException("Order " + request.orderId() + " was not found"));
        if (order.getStatus() != OrderStatus.READY) {
            throw new IllegalArgumentException("Order must be READY before payment");
        }
        if (paymentRepository.findByOrderOrderID(order.getOrderID()).isPresent()) {
            throw new IllegalArgumentException("Order has already been paid");
        }
        order.calculateTotal();
        Cashier cashier = cashierRepository.findAll().stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("No cashier is configured"));
        Payment payment;
        if (request.method() == PaymentMethod.CASH) {
            if (request.cashReceived() == null) throw new IllegalArgumentException("cashReceived is required for CASH");
            if (request.cashReceived().compareTo(order.getTotal()) < 0) {
                throw new IllegalArgumentException("cashReceived must be at least the bill total");
            }
            if (request.cardNumber() != null) throw new IllegalArgumentException("cardNumber is not used for CASH");
            payment = new CashPayment(order, request.cashReceived(), cashier);
        } else {
            if (request.cardNumber() == null || !request.cardNumber().matches("\\d{12,19}")) {
                throw new IllegalArgumentException("A card number containing 12 to 19 digits is required for CARD");
            }
            if (request.cashReceived() != null) throw new IllegalArgumentException("cashReceived is not used for CARD");
            payment = new CardPayment(order, request.cardNumber(), cashier);
        }
        order.updateStatus(OrderStatus.PAID);
        order.setPayment(payment);
        orderRepository.save(order);
        return toResponse(paymentRepository.save(payment));
    }

    @Transactional
    public ReceiptResponse receipt(Long orderId) {
        Payment payment = paymentRepository.findByOrderOrderID(orderId)
                .orElseThrow(() -> new NotFoundException("No receipt found for order " + orderId));
        Order order = payment.getOrder();
        CashPayment cash = payment instanceof CashPayment value ? value : null;
        CardPayment card = payment instanceof CardPayment value ? value : null;
        return new ReceiptResponse(payment.getPaymentID(), order.getOrderID(), order.getCustomer().getName(),
                order instanceof DineInOrder ? "DINE_IN" : "TAKEAWAY",
                order.getItems().stream().map(menuService::toResponse).toList(), payment.getAmount(),
                cash != null ? "CASH" : "CARD", cash != null ? cash.getCashReceived() : null,
                cash != null ? cash.getChange() : null, card != null ? card.getCardNumber() : null,
                payment.getPaidAt());
    }

    private PaymentResponse toResponse(Payment payment) {
        CashPayment cash = payment instanceof CashPayment value ? value : null;
        CardPayment card = payment instanceof CardPayment value ? value : null;
        return new PaymentResponse(payment.getPaymentID(), payment.getOrder().getOrderID(),
                cash != null ? PaymentMethod.CASH : PaymentMethod.CARD, payment.getAmount(),
                cash != null ? cash.getCashReceived() : null, cash != null ? cash.getChange() : null,
                card != null ? card.getCardNumber() : null, payment.getPaidAt());
    }
}
