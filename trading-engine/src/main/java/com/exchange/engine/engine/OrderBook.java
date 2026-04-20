package com.exchange.engine.engine;

import com.exchange.common.enums.Direction;
import com.exchange.common.enums.OrderStatus;
import com.exchange.common.event.OrderResultEvent;
import com.exchange.common.event.TradeEvent;

import java.math.BigDecimal;
import java.util.*;

/**
 * In-memory order book with price-time priority matching.
 * NOT thread-safe — must be accessed from a single thread.
 */
public class OrderBook {

    // Buy side: highest price first, then FIFO within same price
    private final TreeMap<BigDecimal, Deque<OrderBookEntry>> buyOrders =
            new TreeMap<>(Comparator.reverseOrder());

    // Sell side: lowest price first, then FIFO within same price
    private final TreeMap<BigDecimal, Deque<OrderBookEntry>> sellOrders = new TreeMap<>();

    // Fast lookup by orderId for cancellation
    private final Map<String, OrderBookEntry> activeOrders = new HashMap<>();

    /**
     * Try to match the incoming taker order against resting maker orders.
     * Returns a MatchResult with all generated trade events.
     */
    public MatchResult match(OrderBookEntry taker) {
        MatchResult result = new MatchResult(taker);

        TreeMap<BigDecimal, Deque<OrderBookEntry>> oppositeBook =
                taker.direction == Direction.BUY ? sellOrders : buyOrders;

        while (!taker.isFullyFilled() && !oppositeBook.isEmpty()) {
            Map.Entry<BigDecimal, Deque<OrderBookEntry>> bestEntry =
                    taker.direction == Direction.BUY
                            ? oppositeBook.firstEntry()   // lowest ask
                            : oppositeBook.lastEntry();   // highest bid

            BigDecimal makerPrice = bestEntry.getKey();

            // Check if prices cross
            boolean pricesCross = taker.direction == Direction.BUY
                    ? taker.price.compareTo(makerPrice) >= 0
                    : taker.price.compareTo(makerPrice) <= 0;

            if (!pricesCross) break;

            Deque<OrderBookEntry> queue = bestEntry.getValue();
            while (!taker.isFullyFilled() && !queue.isEmpty()) {
                OrderBookEntry maker = queue.peekFirst();

                // Skip self-trade (same user on both sides)
                if (maker.userId.equals(taker.userId)) {
                    break;
                }

                BigDecimal tradeQty = taker.remainingQuantity().min(maker.remainingQuantity());

                taker.filledQuantity = taker.filledQuantity.add(tradeQty);
                maker.filledQuantity = maker.filledQuantity.add(tradeQty);

                TradeEvent trade = buildTradeEvent(taker, maker, makerPrice, tradeQty);
                result.trades.add(trade);

                if (maker.isFullyFilled()) {
                    queue.pollFirst();
                    activeOrders.remove(maker.orderId);
                }
            }

            if (queue.isEmpty()) {
                oppositeBook.remove(makerPrice);
            }
        }

        // If taker has remaining quantity, add it to the resting book
        if (!taker.isFullyFilled()) {
            addToBook(taker);
        }

        result.takerResult = buildOrderResult(taker);
        return result;
    }

    /** Cancel an active order. Returns the cancelled entry or null if not found. */
    public OrderBookEntry cancel(String orderId) {
        OrderBookEntry entry = activeOrders.remove(orderId);
        if (entry == null) return null;

        TreeMap<BigDecimal, Deque<OrderBookEntry>> book =
                entry.direction == Direction.BUY ? buyOrders : sellOrders;

        Deque<OrderBookEntry> queue = book.get(entry.price);
        if (queue != null) {
            queue.remove(entry);
            if (queue.isEmpty()) {
                book.remove(entry.price);
            }
        }
        return entry;
    }

    public boolean hasOrder(String orderId) {
        return activeOrders.containsKey(orderId);
    }

    public BigDecimal bestBid() {
        return buyOrders.isEmpty() ? null : buyOrders.firstKey();
    }

    public BigDecimal bestAsk() {
        return sellOrders.isEmpty() ? null : sellOrders.firstKey();
    }

    /** Returns top N price levels for order book snapshot. */
    public Map<String, Object> snapshot(int levels) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("bids", getDepth(buyOrders, levels));
        snap.put("asks", getDepth(sellOrders, levels));
        snap.put("bestBid", bestBid());
        snap.put("bestAsk", bestAsk());
        snap.put("activeOrderCount", activeOrders.size());
        return snap;
    }

    private List<BigDecimal[]> getDepth(TreeMap<BigDecimal, Deque<OrderBookEntry>> book, int levels) {
        List<BigDecimal[]> depth = new ArrayList<>();
        int count = 0;
        for (Map.Entry<BigDecimal, Deque<OrderBookEntry>> e : book.entrySet()) {
            if (count++ >= levels) break;
            BigDecimal totalQty = e.getValue().stream()
                    .map(OrderBookEntry::remainingQuantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            depth.add(new BigDecimal[]{e.getKey(), totalQty});
        }
        return depth;
    }

    private void addToBook(OrderBookEntry entry) {
        TreeMap<BigDecimal, Deque<OrderBookEntry>> book =
                entry.direction == Direction.BUY ? buyOrders : sellOrders;
        book.computeIfAbsent(entry.price, k -> new ArrayDeque<>()).addLast(entry);
        activeOrders.put(entry.orderId, entry);
    }

    private TradeEvent buildTradeEvent(OrderBookEntry taker, OrderBookEntry maker,
                                       BigDecimal price, BigDecimal qty) {
        TradeEvent trade = new TradeEvent();
        trade.tradeId = "T" + Math.min(taker.sequenceId, maker.sequenceId)
                + "-" + Math.max(taker.sequenceId, maker.sequenceId);

        if (taker.direction == Direction.BUY) {
            trade.buyOrderId = taker.orderId;
            trade.sellOrderId = maker.orderId;
            trade.buyUserId = taker.userId;
            trade.sellUserId = maker.userId;
            trade.buyOrderFullyFilled = taker.isFullyFilled();
            trade.sellOrderFullyFilled = maker.isFullyFilled();
            trade.buyOrderRemainingQty = taker.remainingQuantity();
            trade.sellOrderRemainingQty = maker.remainingQuantity();
        } else {
            trade.buyOrderId = maker.orderId;
            trade.sellOrderId = taker.orderId;
            trade.buyUserId = maker.userId;
            trade.sellUserId = taker.userId;
            trade.buyOrderFullyFilled = maker.isFullyFilled();
            trade.sellOrderFullyFilled = taker.isFullyFilled();
            trade.buyOrderRemainingQty = maker.remainingQuantity();
            trade.sellOrderRemainingQty = taker.remainingQuantity();
        }

        trade.price = price;
        trade.quantity = qty;
        trade.createdAt = System.currentTimeMillis();
        return trade;
    }

    private OrderResultEvent buildOrderResult(OrderBookEntry entry) {
        OrderResultEvent result = new OrderResultEvent();
        result.orderId = entry.orderId;
        result.userId = entry.userId;
        result.filledQuantity = entry.filledQuantity;
        result.remainingQuantity = entry.remainingQuantity();
        result.price = entry.price;
        result.createdAt = System.currentTimeMillis();

        if (entry.isFullyFilled()) {
            result.status = OrderStatus.FULLY_FILLED;
        } else if (entry.filledQuantity.compareTo(BigDecimal.ZERO) > 0) {
            result.status = OrderStatus.PARTIAL_FILLED;
        } else {
            result.status = OrderStatus.PENDING;
        }
        return result;
    }
}
