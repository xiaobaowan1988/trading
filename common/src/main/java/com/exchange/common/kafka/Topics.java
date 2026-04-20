package com.exchange.common.kafka;

public final class Topics {

    private Topics() {}

    /** Raw order requests from order-api → trading-engine (sequencer). */
    public static final String ORDER_REQUEST = "order.request";

    /** Trade results from trading-engine → clearing, market-data, push, order-api. */
    public static final String TRADE_RESULT = "trade.result";

    /** Order status updates from trading-engine → order-api, push. */
    public static final String ORDER_RESULT = "order.result";

    /** Cancel results from trading-engine → order-api, clearing, push. */
    public static final String CANCEL_RESULT = "cancel.result";

    /** Tick data from trading-engine → market-data, push. */
    public static final String TICK = "tick";
}
