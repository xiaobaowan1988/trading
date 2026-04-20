package com.exchange.common.event;

public class OrderCancelEvent extends AbstractEvent {

    public Long userId;
    public String orderId;

    @Override
    public String getEventType() {
        return "ORDER_CANCEL";
    }
}
