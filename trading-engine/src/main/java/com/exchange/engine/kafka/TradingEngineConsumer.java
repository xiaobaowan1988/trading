package com.exchange.engine.kafka;

import com.exchange.common.event.*;
import com.exchange.common.kafka.Topics;
import com.exchange.common.util.JsonUtil;
import com.exchange.engine.engine.MatchingEngine;
import com.exchange.engine.service.SequencerService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Single entry point into the matching engine.
 * Processes exactly one message at a time (concurrency=1, manual ack).
 */
@Component
public class TradingEngineConsumer {

    private static final Logger log = LoggerFactory.getLogger(TradingEngineConsumer.class);

    private final MatchingEngine matchingEngine;
    private final SequencerService sequencerService;
    private final TradingEngineProducer producer;

    public TradingEngineConsumer(MatchingEngine matchingEngine,
                                  SequencerService sequencerService,
                                  TradingEngineProducer producer) {
        this.matchingEngine = matchingEngine;
        this.sequencerService = sequencerService;
        this.producer = producer;
    }

    @KafkaListener(
            topics = Topics.ORDER_REQUEST,
            groupId = "trading-engine",
            containerFactory = "singleThreadKafkaListenerContainerFactory"
    )
    public void consume(ConsumerRecord<String, String> record, Acknowledgment ack) {
        String json = record.value();
        log.debug("Received event: {}", json);

        try {
            AbstractEvent event = JsonUtil.fromJson(json, AbstractEvent.class);

            if (event instanceof OrderRequestEvent orderRequest) {
                long seq = sequencerService.nextSequence();
                orderRequest.sequenceId = seq;
                log.info("Processing order request: orderId={}, seq={}", orderRequest.orderId, seq);

                List<AbstractEvent> outputs = matchingEngine.processOrderRequest(orderRequest);
                publishResults(outputs);

            } else if (event instanceof OrderCancelEvent cancelEvent) {
                long seq = sequencerService.nextSequence();
                cancelEvent.sequenceId = seq;
                log.info("Processing cancel request: orderId={}, seq={}", cancelEvent.orderId, seq);

                CancelResultEvent result = matchingEngine.processOrderCancel(cancelEvent);
                if (result != null) {
                    producer.publishCancelResult(result);
                }
            } else {
                log.warn("Unknown event type: {}", event.getClass().getSimpleName());
            }

            ack.acknowledge();

        } catch (Exception e) {
            log.error("Failed to process event: {}", json, e);
            // Do not acknowledge - Kafka will redeliver
        }
    }

    private void publishResults(List<AbstractEvent> outputs) {
        for (AbstractEvent output : outputs) {
            if (output instanceof TradeEvent trade) {
                producer.publishTrade(trade);
            } else if (output instanceof OrderResultEvent orderResult) {
                producer.publishOrderResult(orderResult);
            }
        }
    }
}
