package com.exchange.common.event;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "eventType")
@JsonSubTypes({
    @JsonSubTypes.Type(value = OrderRequestEvent.class, name = "ORDER_REQUEST"),
    @JsonSubTypes.Type(value = OrderCancelEvent.class, name = "ORDER_CANCEL"),
    @JsonSubTypes.Type(value = TradeEvent.class, name = "TRADE"),
    @JsonSubTypes.Type(value = OrderResultEvent.class, name = "ORDER_RESULT"),
    @JsonSubTypes.Type(value = CancelResultEvent.class, name = "CANCEL_RESULT")
})
public abstract class AbstractEvent {

    public long sequenceId = 0;
    public String uniqueId;
    public long createdAt = System.currentTimeMillis();

    public abstract String getEventType();
}
