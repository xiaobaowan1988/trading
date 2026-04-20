package com.exchange.engine.engine;

import com.exchange.common.enums.OrderStatus;
import com.exchange.common.event.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Single-threaded, deterministic matching engine.
 * All state is in-memory; can be recovered by replaying all events.
 */
@Component
public class MatchingEngine {

    private static final Logger log = LoggerFactory.getLogger(MatchingEngine.class);

    private final OrderBook orderBook = new OrderBook();
    private long lastSequenceId = 0;

    /**
     * Process a sequenced order request event.
     * Returns a list of output events (trades + order results).
     */
    public synchronized List<AbstractEvent> processOrderRequest(OrderRequestEvent event) {
        List<AbstractEvent> outputs = new ArrayList<>();

        if (event.sequenceId <= lastSequenceId) {
            log.warn("Duplicate or out-of-order event: seq={}, last={}", event.sequenceId, lastSequenceId);
            return outputs;
        }
        lastSequenceId = event.sequenceId;

        OrderBookEntry taker = new OrderBookEntry(
                event.orderId,
                event.userId,
                event.direction,
                event.price,
                event.quantity,
                event.sequenceId
        );

        MatchResult result = orderBook.match(taker);

        // Emit all trade events
        outputs.addAll(result.trades);

        // Emit maker order result events for fully-filled makers
        for (TradeEvent trade : result.trades) {
            String makerOrderId = taker.orderId.equals(trade.buyOrderId)
                    ? trade.sellOrderId : trade.buyOrderId;
            Long makerUserId = taker.orderId.equals(trade.buyOrderId)
                    ? trade.sellUserId : trade.buyUserId;
            boolean makerFullyFilled = taker.orderId.equals(trade.buyOrderId)
                    ? trade.sellOrderFullyFilled : trade.buyOrderFullyFilled;

            if (makerFullyFilled) {
                OrderResultEvent makerResult = new OrderResultEvent();
                makerResult.orderId = makerOrderId;
                makerResult.userId = makerUserId;
                makerResult.status = OrderStatus.FULLY_FILLED;
                makerResult.filledQuantity = trade.quantity;
                makerResult.remainingQuantity = taker.orderId.equals(trade.buyOrderId)
                        ? trade.sellOrderRemainingQty : trade.buyOrderRemainingQty;
                makerResult.price = trade.price;
                makerResult.createdAt = System.currentTimeMillis();
                outputs.add(makerResult);
            }
        }

        // Emit taker order result
        if (result.takerResult != null) {
            result.takerResult.sequenceId = event.sequenceId;
            outputs.add(result.takerResult);
        }

        log.debug("Processed order {}: {} trades generated, status={}",
                event.orderId, result.trades.size(),
                result.takerResult != null ? result.takerResult.status : "N/A");
        return outputs;
    }

    /**
     * Process a cancel request. Returns a CancelResultEvent.
     */
    public synchronized CancelResultEvent processOrderCancel(OrderCancelEvent event) {
        if (event.sequenceId <= lastSequenceId) {
            log.warn("Duplicate cancel event: seq={}", event.sequenceId);
            return null;
        }
        lastSequenceId = event.sequenceId;

        CancelResultEvent result = new CancelResultEvent();
        result.orderId = event.orderId;
        result.userId = event.userId;
        result.sequenceId = event.sequenceId;
        result.createdAt = System.currentTimeMillis();

        OrderBookEntry cancelled = orderBook.cancel(event.orderId);
        if (cancelled == null) {
            result.success = false;
            result.status = OrderStatus.REJECTED;
            result.message = "Order not found or already filled/cancelled";
        } else {
            result.success = true;
            result.status = OrderStatus.CANCELLED;
            result.unFrozenAmount = cancelled.remainingQuantity();
            log.info("Cancelled order {}, remaining qty={}", event.orderId, cancelled.remainingQuantity());
        }
        return result;
    }

    public Map<String, Object> getOrderBookSnapshot(int levels) {
        return orderBook.snapshot(levels);
    }

    public long getLastSequenceId() {
        return lastSequenceId;
    }
}
