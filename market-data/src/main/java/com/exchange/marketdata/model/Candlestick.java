package com.exchange.marketdata.model;

import java.math.BigDecimal;

public class Candlestick {

    private String symbol;
    private String period;   // "1m", "5m", "1h", "1d"
    private long openTime;
    private long closeTime;
    private BigDecimal open;
    private BigDecimal high;
    private BigDecimal low;
    private BigDecimal close;
    private BigDecimal volume;
    private long tradeCount;
    private boolean closed;

    public Candlestick() {}

    public Candlestick(String symbol, String period, long openTime, BigDecimal firstPrice) {
        this.symbol = symbol;
        this.period = period;
        this.openTime = openTime;
        this.open = firstPrice;
        this.high = firstPrice;
        this.low = firstPrice;
        this.close = firstPrice;
        this.volume = BigDecimal.ZERO;
        this.tradeCount = 0;
        this.closed = false;
    }

    public void update(BigDecimal price, BigDecimal quantity) {
        if (high == null || price.compareTo(high) > 0) high = price;
        if (low == null || price.compareTo(low) < 0) low = price;
        close = price;
        volume = volume.add(quantity);
        tradeCount++;
    }

    // Getters
    public String getSymbol() { return symbol; }
    public String getPeriod() { return period; }
    public long getOpenTime() { return openTime; }
    public long getCloseTime() { return closeTime; }
    public BigDecimal getOpen() { return open; }
    public BigDecimal getHigh() { return high; }
    public BigDecimal getLow() { return low; }
    public BigDecimal getClose() { return close; }
    public BigDecimal getVolume() { return volume; }
    public long getTradeCount() { return tradeCount; }
    public boolean isClosed() { return closed; }

    // Setters
    public void setSymbol(String symbol) { this.symbol = symbol; }
    public void setPeriod(String period) { this.period = period; }
    public void setOpenTime(long openTime) { this.openTime = openTime; }
    public void setCloseTime(long closeTime) { this.closeTime = closeTime; }
    public void setOpen(BigDecimal open) { this.open = open; }
    public void setHigh(BigDecimal high) { this.high = high; }
    public void setLow(BigDecimal low) { this.low = low; }
    public void setClose(BigDecimal close) { this.close = close; }
    public void setVolume(BigDecimal volume) { this.volume = volume; }
    public void setTradeCount(long tradeCount) { this.tradeCount = tradeCount; }
    public void setClosed(boolean closed) { this.closed = closed; }
}
