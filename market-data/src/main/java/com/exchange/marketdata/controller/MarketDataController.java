package com.exchange.marketdata.controller;

import com.exchange.common.ApiResponse;
import com.exchange.marketdata.model.Candlestick;
import com.exchange.marketdata.model.TickData;
import com.exchange.marketdata.service.MarketDataService;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/market")
public class MarketDataController {

    private final MarketDataService marketDataService;

    public MarketDataController(MarketDataService marketDataService) {
        this.marketDataService = marketDataService;
    }

    /**
     * Get OHLCV candlestick data.
     * period: 1m, 5m, 15m, 1h, 4h, 1d
     */
    @GetMapping("/candles")
    public ApiResponse<List<Candlestick>> getCandles(
            @RequestParam(defaultValue = "AAPL") String symbol,
            @RequestParam(defaultValue = "1m") String period,
            @RequestParam(defaultValue = "100") int limit) {
        return ApiResponse.ok(marketDataService.getCandles(symbol, period, Math.min(limit, 500)));
    }

    /** Get recent trade ticks. */
    @GetMapping("/ticks")
    public ApiResponse<List<TickData>> getTicks(
            @RequestParam(defaultValue = "AAPL") String symbol,
            @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(marketDataService.getTicks(symbol, Math.min(limit, 1000)));
    }

    /** Get 24-hour ticker statistics. */
    @GetMapping("/ticker")
    public ApiResponse<Map<String, BigDecimal>> getTicker(
            @RequestParam(defaultValue = "AAPL") String symbol) {
        return ApiResponse.ok(marketDataService.getTicker(symbol));
    }
}
