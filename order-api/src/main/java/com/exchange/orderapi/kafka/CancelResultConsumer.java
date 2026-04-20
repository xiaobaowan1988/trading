package com.exchange.orderapi.kafka;

import com.exchange.common.enums.OrderStatus;
import com.exchange.common.event.CancelResultEvent;
import com.exchange.common.kafka.Topics;
import com.exchange.common.util.JsonUtil;
import com.exchange.orderapi.entity.OrderEntity;
import com.exchange.orderapi.repository.OrderRepository;
import com.exchange.orderapi.service.ClearingClient;
import com.exchange.orderapi.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class CancelResultConsumer {

    private static final Logger log = LoggerFactory.getLogger(CancelResultConsumer.class);

    private final OrderService orderService;
    private final OrderRepository orderRepository;
    private final ClearingClient clearingClient;

    public CancelResultConsumer(OrderService orderService,
                                 OrderRepository orderRepository,
                                 ClearingClient clearingClient) {
        this.orderService = orderService;
        this.orderRepository = orderRepository;
        this.clearingClient = clearingClient;
    }

    @KafkaListener(topics = Topics.CANCEL_RESULT, groupId = "order-api-cancel")
    public void onCancelResult(String message) {
        try {
            CancelResultEvent event = JsonUtil.fromJson(message, CancelResultEvent.class);
            log.info("Received cancel result: orderId={}, success={}, status={}",
                    event.orderId, event.success, event.status);

            if (event.success) {
                // Update order to CANCELLED
                orderService.updateOrderStatus(event.orderId, event.userId, OrderStatus.CANCELLED);

                // Unfreeze remaining assets
                Optional<OrderEntity> orderOpt = orderRepository.findById(event.orderId);
                orderOpt.ifPresent(order -> {
                    java.math.BigDecimal remaining = order.getQuantity().subtract(order.getFilledQuantity());
                    if (remaining.compareTo(java.math.BigDecimal.ZERO) > 0) {
                        clearingClient.unfreezeAssets(
                                event.userId, event.orderId,
                                order.getDirection(), remaining, order.getPrice());
                    }
                });
            }
        } catch (Exception e) {
            log.error("Failed to process cancel result: {}", message, e);
        }
    }
}
