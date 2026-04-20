package com.exchange.engine.engine;

import com.exchange.common.event.TradeEvent;
import com.exchange.common.event.OrderResultEvent;

import java.util.ArrayList;
import java.util.List;

public class MatchResult {

    public final OrderBookEntry takerOrder;
    public final List<TradeEvent> trades = new ArrayList<>();
    public OrderResultEvent takerResult;

    public MatchResult(OrderBookEntry takerOrder) {
        this.takerOrder = takerOrder;
    }

    public boolean hasMatches() {
        return !trades.isEmpty();
    }
}
