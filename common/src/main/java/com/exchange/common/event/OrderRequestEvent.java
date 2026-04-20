package com.exchange.common.event;

import com.exchange.common.enums.Direction;
import com.exchange.common.enums.OrderType;

import java.math.BigDecimal;

public class OrderRequestEvent extends AbstractEvent {

    public Long userId;
    public String orderId;
    public OrderType type = OrderType.LIMIT;
    public Direction direction;
    public BigDecimal price;
    public BigDecimal quantity;

    @Override
    public String getEventType() {
        return "ORDER_REQUEST";
    }
}
