package com.exchange.marketdata.model;

import java.math.BigDecimal;

public class TickData {

    private String tradeId;
    private BigDecimal price;
    private BigDecimal quantity;
    private long timestamp;
    private String direction; // "BUY" or "SELL" (taker direction)

    public TickData() {}

    public TickData(String tradeId, BigDecimal price, BigDecimal quantity,
                    long timestamp, String direction) {
        this.tradeId = tradeId;
        this.price = price;
        this.quantity = quantity;
        this.timestamp = timestamp;
        this.direction = direction;
    }

    public String getTradeId() { return tradeId; }
    public BigDecimal getPrice() { return price; }
    public BigDecimal getQuantity() { return quantity; }
    public long getTimestamp() { return timestamp; }
    public String getDirection() { return direction; }
}
