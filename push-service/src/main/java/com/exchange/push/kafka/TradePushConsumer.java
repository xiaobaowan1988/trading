package com.exchange.push.kafka;

import com.exchange.common.event.CancelResultEvent;
import com.exchange.common.event.OrderResultEvent;
import com.exchange.common.event.TradeEvent;
import com.exchange.common.kafka.Topics;
import com.exchange.common.util.JsonUtil;
import com.exchange.push.websocket.MarketWebSocketHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class TradePushConsumer {

    private static final Logger log = LoggerFactory.getLogger(TradePushConsumer.class);

    private final MarketWebSocketHandler webSocketHandler;

    public TradePushConsumer(MarketWebSocketHandler webSocketHandler) {
        this.webSocketHandler = webSocketHandler;
    }

    @KafkaListener(topics = Topics.TRADE_RESULT, groupId = "push-trade")
    public void onTrade(String message) {
        try {
            TradeEvent event = JsonUtil.fromJson(message, TradeEvent.class);
            webSocketHandler.broadcastTrade(event);

            // Also notify the buyer and seller individually
            webSocketHandler.pushOrderUpdate(event.buyUserId, event);
            webSocketHandler.pushOrderUpdate(event.sellUserId, event);
        } catch (Exception e) {
            log.error("Push trade failed: {}", message, e);
        }
    }

    @KafkaListener(topics = Topics.ORDER_RESULT, groupId = "push-order")
    public void onOrderResult(String message) {
        try {
            OrderResultEvent event = JsonUtil.fromJson(message, OrderResultEvent.class);
            webSocketHandler.pushOrderUpdate(event.userId, event);
        } catch (Exception e) {
            log.error("Push order result failed: {}", message, e);
        }
    }

    @KafkaListener(topics = Topics.CANCEL_RESULT, groupId = "push-cancel")
    public void onCancelResult(String message) {
        try {
            CancelResultEvent event = JsonUtil.fromJson(message, CancelResultEvent.class);
            webSocketHandler.pushOrderUpdate(event.userId, event);
        } catch (Exception e) {
            log.error("Push cancel result failed: {}", message, e);
        }
    }
}
