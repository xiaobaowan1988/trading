package com.exchange.common.event;

import com.exchange.common.enums.OrderStatus;

import java.math.BigDecimal;

public class OrderResultEvent extends AbstractEvent {

    public String orderId;
    public Long userId;
    public OrderStatus status;
    public BigDecimal filledQuantity;
    public BigDecimal remainingQuantity;
    public BigDecimal price;
    public String message;

    @Override
    public String getEventType() {
        return "ORDER_RESULT";
    }
}
