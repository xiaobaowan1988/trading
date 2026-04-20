package com.exchange.marketdata.kafka;

import com.exchange.common.event.TradeEvent;
import com.exchange.common.kafka.Topics;
import com.exchange.common.util.JsonUtil;
import com.exchange.marketdata.service.MarketDataService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class MarketDataConsumer {

    private static final Logger log = LoggerFactory.getLogger(MarketDataConsumer.class);

    private final MarketDataService marketDataService;

    public MarketDataConsumer(MarketDataService marketDataService) {
        this.marketDataService = marketDataService;
    }

    @KafkaListener(topics = Topics.TRADE_RESULT, groupId = "market-data-trade")
    public void onTrade(String message) {
        try {
            TradeEvent event = JsonUtil.fromJson(message, TradeEvent.class);
            marketDataService.processTrade(event);
        } catch (Exception e) {
            log.error("Failed to process trade for market data: {}", message, e);
        }
    }
}
