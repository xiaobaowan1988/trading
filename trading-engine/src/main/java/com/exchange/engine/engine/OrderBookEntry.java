package com.exchange.engine.engine;

import com.exchange.common.enums.Direction;

import java.math.BigDecimal;

public class OrderBookEntry {

    public final String orderId;
    public final Long userId;
    public final Direction direction;
    public final BigDecimal price;
    public final long sequenceId;
    public BigDecimal quantity;
    public BigDecimal filledQuantity;

    public OrderBookEntry(String orderId, Long userId, Direction direction,
                          BigDecimal price, BigDecimal quantity, long sequenceId) {
        this.orderId = orderId;
        this.userId = userId;
        this.direction = direction;
        this.price = price;
        this.quantity = quantity;
        this.filledQuantity = BigDecimal.ZERO;
        this.sequenceId = sequenceId;
    }

    public BigDecimal remainingQuantity() {
        return quantity.subtract(filledQuantity);
    }

    public boolean isFullyFilled() {
        return remainingQuantity().compareTo(BigDecimal.ZERO) == 0;
    }

    @Override
    public String toString() {
        return String.format("Order{id=%s, dir=%s, price=%s, qty=%s, filled=%s}",
                orderId, direction, price, quantity, filledQuantity);
    }
}
