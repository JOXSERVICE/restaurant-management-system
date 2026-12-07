package com.restaurant.web;

import com.restaurant.domain.OrderStatus;
import com.restaurant.dto.ApiDtos.OrderResponse;
import com.restaurant.dto.ApiDtos.PaymentRequestCommand;
import com.restaurant.dto.ApiDtos.PaymentRequestConfirmation;
import com.restaurant.dto.ApiDtos.PaymentRequest;
import com.restaurant.dto.ApiDtos.PaymentResponse;
import com.restaurant.dto.ApiDtos.ReceiptResponse;
import com.restaurant.service.OrderService;
import com.restaurant.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api")
public class PaymentController {
    private final PaymentService paymentService;
    private final OrderService orderService;

    public PaymentController(PaymentService paymentService, OrderService orderService) {
        this.paymentService = paymentService;
        this.orderService = orderService;
    }

    @GetMapping("/payments/pending")
    public List<OrderResponse> pending() {
        return orderService.readyForPayment();
    }

    @PostMapping("/payments")
    public PaymentResponse pay(@Valid @RequestBody PaymentRequest request) {
        return paymentService.process(request);
    }

    @PostMapping("/payments/request")
    public PaymentRequestConfirmation requestPayment(@Valid @RequestBody PaymentRequestCommand request) {
        OrderResponse order = orderService.get(request.orderId());
        if (order.status() != OrderStatus.READY) {
            throw new IllegalArgumentException("Payment can be requested when the order is READY");
        }
        return new PaymentRequestConfirmation(order.orderId(), order.status(), order.total());
    }

    @GetMapping("/payments/{orderId}/receipt")
    public ReceiptResponse receipt(@PathVariable Long orderId) { return paymentService.receipt(orderId); }
}
