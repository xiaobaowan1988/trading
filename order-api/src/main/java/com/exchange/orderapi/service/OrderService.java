package com.exchange.orderapi.service;

import com.exchange.common.enums.OrderStatus;
import com.exchange.common.event.OrderCancelEvent;
import com.exchange.common.event.OrderRequestEvent;
import com.exchange.common.kafka.Topics;
import com.exchange.common.util.JsonUtil;
import com.exchange.orderapi.dto.OrderResponse;
import com.exchange.orderapi.dto.PlaceOrderRequest;
import com.exchange.orderapi.entity.OrderEntity;
import com.exchange.orderapi.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ClearingClient clearingClient;

    public OrderService(OrderRepository orderRepository,
                        KafkaTemplate<String, String> kafkaTemplate,
                        ClearingClient clearingClient) {
        this.orderRepository = orderRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.clearingClient = clearingClient;
    }

    @Transactional
    public OrderResponse placeOrder(PlaceOrderRequest req, Long userId) {
        if (req.getType() == com.exchange.common.enums.OrderType.LIMIT && req.getPrice() == null) {
            throw new IllegalArgumentException("Price is required for LIMIT orders");
        }

        String orderId = UUID.randomUUID().toString();
        BigDecimal price = req.getPrice() != null ? req.getPrice() : BigDecimal.ZERO;

        // Freeze assets before sending to matching engine
        boolean frozen = clearingClient.freezeAssets(
                userId, orderId, req.getDirection(), price, req.getQuantity());
        if (!frozen) {
            throw new IllegalStateException("Insufficient balance or clearing service unavailable");
        }

        // Persist order with PENDING status
        OrderEntity order = new OrderEntity();
        order.setId(orderId);
        order.setUserId(userId);
        order.setType(req.getType());
        order.setDirection(req.getDirection());
        order.setPrice(price);
        order.setQuantity(req.getQuantity());
        order.setFilledQuantity(BigDecimal.ZERO);
        order.setStatus(OrderStatus.PENDING);
        orderRepository.save(order);

        // Publish order event to Kafka
        OrderRequestEvent event = new OrderRequestEvent();
        event.uniqueId = orderId;
        event.orderId = orderId;
        event.userId = userId;
        event.type = req.getType();
        event.direction = req.getDirection();
        event.price = price;
        event.quantity = req.getQuantity();

        kafkaTemplate.send(Topics.ORDER_REQUEST, orderId, JsonUtil.toJson(event));
        log.info("Order placed: orderId={}, userId={}, dir={}, price={}, qty={}",
                orderId, userId, req.getDirection(), price, req.getQuantity());

        return OrderResponse.from(order);
    }

    @Transactional
    public OrderResponse cancelOrder(String orderId, Long userId) {
        OrderEntity order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + orderId));

        if (order.getStatus() == OrderStatus.FULLY_FILLED
                || order.getStatus() == OrderStatus.CANCELLED
                || order.getStatus() == OrderStatus.REJECTED) {
            throw new IllegalStateException("Order cannot be cancelled, status=" + order.getStatus());
        }

        OrderCancelEvent event = new OrderCancelEvent();
        event.uniqueId = UUID.randomUUID().toString();
        event.orderId = orderId;
        event.userId = userId;

        kafkaTemplate.send(Topics.ORDER_REQUEST, orderId, JsonUtil.toJson(event));
        log.info("Cancel request sent: orderId={}, userId={}", orderId, userId);

        return OrderResponse.from(order);
    }

    public OrderResponse getOrder(String orderId, Long userId) {
        return orderRepository.findByIdAndUserId(orderId, userId)
                .map(OrderResponse::from)
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + orderId));
    }

    public Page<OrderResponse> listOrders(Long userId, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return orderRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(OrderResponse::from);
    }

    @Transactional
    public void updateOrderFill(String orderId, BigDecimal filledQty, BigDecimal totalQty) {
        OrderStatus status = filledQty.compareTo(totalQty) >= 0
                ? OrderStatus.FULLY_FILLED : OrderStatus.PARTIAL_FILLED;
        int updated = orderRepository.updateOrderFill(orderId, filledQty, status);
        if (updated > 0) {
            log.debug("Order {} updated: filledQty={}, status={}", orderId, filledQty, status);
        }
    }

    @Transactional
    public void updateOrderStatus(String orderId, Long userId, OrderStatus status) {
        int updated = orderRepository.updateOrderStatus(orderId, userId, status);
        if (updated > 0) {
            log.info("Order {} status updated to {}", orderId, status);
        }
    }
}
