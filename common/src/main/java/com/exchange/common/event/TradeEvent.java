package com.exchange.common.event;

import java.math.BigDecimal;

public class TradeEvent extends AbstractEvent {

    public String tradeId;
    public String buyOrderId;
    public String sellOrderId;
    public Long buyUserId;
    public Long sellUserId;
    public BigDecimal price;
    public BigDecimal quantity;
    public boolean buyOrderFullyFilled;
    public boolean sellOrderFullyFilled;
    public BigDecimal buyOrderRemainingQty;
    public BigDecimal sellOrderRemainingQty;

    @Override
    public String getEventType() {
        return "TRADE";
    }
}
