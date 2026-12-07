package com.restaurant.service;

import com.restaurant.domain.*;
import com.restaurant.dto.ApiDtos.*;
import com.restaurant.repository.CashierRepository;
import com.restaurant.repository.OrderItemRepository;
import com.restaurant.repository.OrderRepository;
import com.restaurant.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;

@Service
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final MenuService menuService;
    private final CashierRepository cashierRepository;
    private final CardPaymentGateway cardPaymentGateway;
    private final PaymentReconciliationService reconciliationService;

    public PaymentService(PaymentRepository paymentRepository, OrderRepository orderRepository,
                          OrderItemRepository orderItemRepository, MenuService menuService,
                          CashierRepository cashierRepository, CardPaymentGateway cardPaymentGateway,
                          PaymentReconciliationService reconciliationService) {
        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.menuService = menuService;
        this.cashierRepository = cashierRepository;
        this.cardPaymentGateway = cardPaymentGateway;
        this.reconciliationService = reconciliationService;
    }

    @Transactional
    public PaymentResponse process(PaymentRequest request) {
        Order order = orderRepository.findByIdForUpdate(request.orderId())
                .orElseThrow(() -> new NotFoundException("Order " + request.orderId() + " was not found"));
        if (order.getStatus() != OrderStatus.READY) {
            throw new IllegalArgumentException("Order must be READY before payment");
        }
        if (paymentRepository.existsByOrderOrderID(order.getOrderID())) {
            throw new IllegalArgumentException("Order has already been paid");
        }

        BigDecimal authoritativeTotal = orderItemRepository.calculateTotalForOrder(order.getOrderID());
        if (authoritativeTotal == null || authoritativeTotal.signum() <= 0) {
            throw new IllegalArgumentException("An order must contain priced items before payment");
        }
        Cashier cashier = cashierRepository.findAll().stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("No cashier is configured"));

        Payment payment;
        if (request.method() == PaymentMethod.CASH) {
            if (request.cashReceived() == null || request.cashReceived().compareTo(authoritativeTotal) < 0) {
                throw new IllegalArgumentException("cashReceived must be at least the bill total");
            }
            if (request.cardLast4() != null) throw new IllegalArgumentException("cardLast4 is not used for CASH");
            payment = new CashPayment(order, authoritativeTotal, request.cashReceived(), cashier);
        } else {
            if (request.cardLast4() == null || !request.cardLast4().matches("\\d{4}")) {
                throw new IllegalArgumentException("Exactly four card digits are required for CARD");
            }
            if (request.cashReceived() != null) throw new IllegalArgumentException("cashReceived is not used for CARD");
            CardPaymentGateway.GatewayApproval approval =
                    cardPaymentGateway.authorize(order.getOrderID(), authoritativeTotal, request.cardLast4());
            if (approval == null || approval.gatewayReference() == null || approval.gatewayReference().isBlank()) {
                throw new IllegalStateException("Card gateway did not return an approval reference");
            }
            scheduleVoidOnRollback(order.getOrderID(), approval.gatewayReference());
            payment = new CardPayment(order, authoritativeTotal, approval.gatewayReference(),
                    request.cardLast4(), cashier);
        }

        order.markPaid(authoritativeTotal);
        Payment saved = paymentRepository.saveAndFlush(payment);
        order.setPayment(saved);
        orderRepository.saveAndFlush(order);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public ReceiptResponse receipt(Long orderId) {
        Payment payment = paymentRepository.findByOrderOrderID(orderId)
                .orElseThrow(() -> new NotFoundException("No committed receipt found for order " + orderId));
        Order order = payment.getOrder();
        CashPayment cash = payment instanceof CashPayment value ? value : null;
        CardPayment card = payment instanceof CardPayment value ? value : null;
        return new ReceiptResponse(payment.getPaymentID(), order.getOrderID(), order.getCustomer().getName(),
                order instanceof DineInOrder ? "DINE_IN" : "TAKEAWAY",
                order.getItems().stream().map(item -> new OrderItemResponse(item.getMenuItem().getItemID(),
                        item.getItemNameSnapshot(), item.getUnitPrice(), item.getQuantity(), item.getLineTotal())).toList(),
                payment.getAmount(), cash != null ? "CASH" : "CARD",
                cash != null ? cash.getCashReceived() : null, cash != null ? cash.getChange() : null,
                card != null ? card.getGatewayReference() : null,
                card != null ? card.getCardLast4() : null, payment.getPaidAt());
    }

    private PaymentResponse toResponse(Payment payment) {
        CashPayment cash = payment instanceof CashPayment value ? value : null;
        CardPayment card = payment instanceof CardPayment value ? value : null;
        return new PaymentResponse(payment.getPaymentID(), payment.getOrder().getOrderID(),
                cash != null ? PaymentMethod.CASH : PaymentMethod.CARD, payment.getAmount(),
                cash != null ? cash.getCashReceived() : null, cash != null ? cash.getChange() : null,
                card != null ? card.getGatewayReference() : null,
                card != null ? card.getCardLast4() : null, payment.getPaidAt());
    }

    private void scheduleVoidOnRollback(Long orderId, String gatewayReference) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) return;
                try {
                    cardPaymentGateway.voidAuthorization(gatewayReference);
                } catch (RuntimeException reversalFailure) {
                    log.error("Card authorization reversal failed for order {}; queuing reconciliation", orderId,
                            reversalFailure);
                    try {
                        reconciliationService.record(orderId, gatewayReference, reversalFailure.getMessage());
                    } catch (RuntimeException queueFailure) {
                        log.error("Could not persist payment reconciliation for order {}", orderId, queueFailure);
                    }
                }
            }
        });
    }
}
