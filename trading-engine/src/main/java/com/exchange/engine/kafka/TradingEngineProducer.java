package com.exchange.engine.kafka;

import com.exchange.common.event.CancelResultEvent;
import com.exchange.common.event.OrderResultEvent;
import com.exchange.common.event.TradeEvent;
import com.exchange.common.kafka.Topics;
import com.exchange.common.util.JsonUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class TradingEngineProducer {

    private static final Logger log = LoggerFactory.getLogger(TradingEngineProducer.class);

    private final KafkaTemplate<String, String> kafkaTemplate;

    public TradingEngineProducer(KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publishTrade(TradeEvent event) {
        String json = JsonUtil.toJson(event);
        kafkaTemplate.send(Topics.TRADE_RESULT, event.tradeId, json);
        log.info("Published trade: tradeId={}, price={}, qty={}", event.tradeId, event.price, event.quantity);
    }

    public void publishOrderResult(OrderResultEvent event) {
        String json = JsonUtil.toJson(event);
        kafkaTemplate.send(Topics.ORDER_RESULT, event.orderId, json);
        log.debug("Published order result: orderId={}, status={}", event.orderId, event.status);
    }

    public void publishCancelResult(CancelResultEvent event) {
        String json = JsonUtil.toJson(event);
        kafkaTemplate.send(Topics.CANCEL_RESULT, event.orderId, json);
        log.info("Published cancel result: orderId={}, success={}", event.orderId, event.success);
    }
}
