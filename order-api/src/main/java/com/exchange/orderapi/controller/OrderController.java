package com.exchange.orderapi.controller;

import com.exchange.common.ApiResponse;
import com.exchange.orderapi.dto.OrderResponse;
import com.exchange.orderapi.dto.PlaceOrderRequest;
import com.exchange.orderapi.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<OrderResponse> placeOrder(
            @Valid @RequestBody PlaceOrderRequest request,
            @RequestHeader("X-User-Id") Long userId) {
        return ApiResponse.ok(orderService.placeOrder(request, userId));
    }

    @DeleteMapping("/{orderId}")
    public ApiResponse<OrderResponse> cancelOrder(
            @PathVariable String orderId,
            @RequestHeader("X-User-Id") Long userId) {
        return ApiResponse.ok(orderService.cancelOrder(orderId, userId));
    }

    @GetMapping("/{orderId}")
    public ApiResponse<OrderResponse> getOrder(
            @PathVariable String orderId,
            @RequestHeader("X-User-Id") Long userId) {
        return ApiResponse.ok(orderService.getOrder(orderId, userId));
    }

    @GetMapping
    public ApiResponse<Page<OrderResponse>> listOrders(
            @RequestHeader("X-User-Id") Long userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(orderService.listOrders(userId, page, size));
    }
}
