package com.exchange.common.event;

import com.exchange.common.enums.OrderStatus;

import java.math.BigDecimal;

public class CancelResultEvent extends AbstractEvent {

    public String orderId;
    public Long userId;
    public OrderStatus status;
    public BigDecimal unFrozenAmount;
    public String assetCode;
    public boolean success;
    public String message;

    @Override
    public String getEventType() {
        return "CANCEL_RESULT";
    }
}
