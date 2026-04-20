package com.exchange.marketdata.service;

import com.exchange.common.event.TradeEvent;
import com.exchange.marketdata.model.Candlestick;
import com.exchange.marketdata.model.TickData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayDeque;

@Service
public class MarketDataService {

    private static final Logger log = LoggerFactory.getLogger(MarketDataService.class);

    // Period durations in milliseconds
    private static final Map<String, Long> PERIODS = Map.of(
            "1m",  60_000L,
            "5m",  300_000L,
            "15m", 900_000L,
            "1h",  3_600_000L,
            "4h",  14_400_000L,
            "1d",  86_400_000L
    );

    private static final int MAX_CANDLES = 500;
    private static final int MAX_TICKS = 1000;

    // symbol -> period -> current open candle
    private final Map<String, Map<String, Candlestick>> openCandles = new ConcurrentHashMap<>();

    // symbol -> period -> list of closed candles (newest last)
    private final Map<String, Map<String, Deque<Candlestick>>> closedCandles = new ConcurrentHashMap<>();

    // symbol -> recent ticks
    private final Map<String, Deque<TickData>> recentTicks = new ConcurrentHashMap<>();

    // 24h stats
    private final Map<String, Map<String, BigDecimal>> ticker24h = new ConcurrentHashMap<>();

    public synchronized void processTrade(TradeEvent event) {
        String symbol = "AAPL"; // For MVP, single symbol

        TickData tick = new TickData(
                event.tradeId, event.price, event.quantity,
                event.createdAt, "TRADE"
        );
        addTick(symbol, tick);
        updateCandlesticks(symbol, event.price, event.quantity, event.createdAt);
        updateTicker(symbol, event.price, event.quantity);

        log.debug("Processed trade: price={}, qty={}", event.price, event.quantity);
    }

    private void addTick(String symbol, TickData tick) {
        Deque<TickData> ticks = recentTicks.computeIfAbsent(symbol, k -> new ArrayDeque<>());
        ticks.addLast(tick);
        while (ticks.size() > MAX_TICKS) {
            ticks.pollFirst();
        }
    }

    private void updateCandlesticks(String symbol, BigDecimal price, BigDecimal quantity, long timestamp) {
        for (Map.Entry<String, Long> periodEntry : PERIODS.entrySet()) {
            String period = periodEntry.getKey();
            long periodMs = periodEntry.getValue();

            long candleOpenTime = (timestamp / periodMs) * periodMs;

            Map<String, Candlestick> symbolOpenCandles =
                    openCandles.computeIfAbsent(symbol, k -> new ConcurrentHashMap<>());

            Candlestick current = symbolOpenCandles.get(period);

            if (current == null) {
                // First trade
                current = new Candlestick(symbol, period, candleOpenTime, price);
                symbolOpenCandles.put(period, current);
            } else if (current.getOpenTime() != candleOpenTime) {
                // New candle period — close current and start new
                current.setClosed(true);
                current.setCloseTime(candleOpenTime - 1);
                addClosedCandle(symbol, period, current);

                current = new Candlestick(symbol, period, candleOpenTime, price);
                symbolOpenCandles.put(period, current);
            }

            current.update(price, quantity);
        }
    }

    private void addClosedCandle(String symbol, String period, Candlestick candle) {
        Map<String, Deque<Candlestick>> symbolCandles =
                closedCandles.computeIfAbsent(symbol, k -> new ConcurrentHashMap<>());
        Deque<Candlestick> deque = symbolCandles.computeIfAbsent(period, k -> new ArrayDeque<>());
        deque.addLast(candle);
        while (deque.size() > MAX_CANDLES) {
            deque.pollFirst();
        }
    }

    private void updateTicker(String symbol, BigDecimal price, BigDecimal quantity) {
        ticker24h.computeIfAbsent(symbol, k -> new ConcurrentHashMap<>());
        Map<String, BigDecimal> stats = ticker24h.get(symbol);

        stats.merge("volume", quantity, BigDecimal::add);
        stats.merge("turnover", price.multiply(quantity), BigDecimal::add);
        stats.put("lastPrice", price);

        if (!stats.containsKey("open24h")) {
            stats.put("open24h", price);
        }
        if (!stats.containsKey("high24h") || price.compareTo(stats.get("high24h")) > 0) {
            stats.put("high24h", price);
        }
        if (!stats.containsKey("low24h") || price.compareTo(stats.get("low24h")) < 0) {
            stats.put("low24h", price);
        }
    }

    public List<Candlestick> getCandles(String symbol, String period, int limit) {
        Map<String, Deque<Candlestick>> symbolCandles = closedCandles.getOrDefault(symbol, Map.of());
        Deque<Candlestick> deque = symbolCandles.getOrDefault(period, new ArrayDeque<>());

        // Include current open candle
        List<Candlestick> result = new ArrayList<>();
        result.addAll(deque);

        Candlestick open = openCandles.getOrDefault(symbol, Map.of()).get(period);
        if (open != null) {
            result.add(open);
        }

        // Return the last `limit` candles
        int fromIndex = Math.max(0, result.size() - limit);
        return result.subList(fromIndex, result.size());
    }

    public List<TickData> getTicks(String symbol, int limit) {
        Deque<TickData> ticks = recentTicks.getOrDefault(symbol, new ArrayDeque<>());
        List<TickData> list = new ArrayList<>(ticks);
        int fromIndex = Math.max(0, list.size() - limit);
        return list.subList(fromIndex, list.size());
    }

    public Map<String, BigDecimal> getTicker(String symbol) {
        return ticker24h.getOrDefault(symbol, Map.of());
    }
}
