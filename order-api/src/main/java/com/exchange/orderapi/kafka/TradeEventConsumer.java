package com.exchange.orderapi.kafka;

import com.exchange.common.event.TradeEvent;
import com.exchange.common.kafka.Topics;
import com.exchange.common.util.JsonUtil;
import com.exchange.orderapi.repository.OrderRepository;
import com.exchange.orderapi.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class TradeEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(TradeEventConsumer.class);

    private final OrderService orderService;
    private final OrderRepository orderRepository;

    public TradeEventConsumer(OrderService orderService, OrderRepository orderRepository) {
        this.orderService = orderService;
        this.orderRepository = orderRepository;
    }

    @KafkaListener(topics = Topics.TRADE_RESULT, groupId = "order-api-trade")
    public void onTrade(String message) {
        try {
            TradeEvent event = JsonUtil.fromJson(message, TradeEvent.class);
            log.info("Received trade: tradeId={}, buy={}, sell={}, price={}, qty={}",
                    event.tradeId, event.buyOrderId, event.sellOrderId, event.price, event.quantity);

            // Update buy order
            orderRepository.findById(event.buyOrderId).ifPresent(order -> {
                java.math.BigDecimal newFilled = order.getFilledQuantity().add(event.quantity);
                orderService.updateOrderFill(event.buyOrderId, newFilled, order.getQuantity());
            });

            // Update sell order
            orderRepository.findById(event.sellOrderId).ifPresent(order -> {
                java.math.BigDecimal newFilled = order.getFilledQuantity().add(event.quantity);
                orderService.updateOrderFill(event.sellOrderId, newFilled, order.getQuantity());
            });

        } catch (Exception e) {
            log.error("Failed to process trade event: {}", message, e);
        }
    }
}
