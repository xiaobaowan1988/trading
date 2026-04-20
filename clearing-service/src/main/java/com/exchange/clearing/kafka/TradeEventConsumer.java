package com.exchange.clearing.kafka;

import com.exchange.clearing.service.ClearingService;
import com.exchange.common.event.TradeEvent;
import com.exchange.common.kafka.Topics;
import com.exchange.common.util.JsonUtil;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
public class TradeEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(TradeEventConsumer.class);

    private final ClearingService clearingService;

    public TradeEventConsumer(ClearingService clearingService) {
        this.clearingService = clearingService;
    }

    @KafkaListener(
            topics = Topics.TRADE_RESULT,
            groupId = "clearing-trade",
            containerFactory = "manualAckKafkaListenerContainerFactory"
    )
    public void onTrade(ConsumerRecord<String, String> record, Acknowledgment ack) {
        String message = record.value();
        try {
            TradeEvent event = JsonUtil.fromJson(message, TradeEvent.class);
            log.info("Settling trade: tradeId={}", event.tradeId);
            clearingService.settleTrade(event);
            ack.acknowledge();
        } catch (Exception e) {
            log.error("Failed to settle trade: {}", message, e);
            // Do not acknowledge — will retry
        }
    }
}
