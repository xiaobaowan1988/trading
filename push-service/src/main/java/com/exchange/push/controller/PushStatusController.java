package com.exchange.push.controller;

import com.exchange.common.ApiResponse;
import com.exchange.push.websocket.MarketWebSocketHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/push")
public class PushStatusController {

    private final MarketWebSocketHandler webSocketHandler;

    public PushStatusController(MarketWebSocketHandler webSocketHandler) {
        this.webSocketHandler = webSocketHandler;
    }

    @GetMapping("/status")
    public ApiResponse<Map<String, Object>> getStatus() {
        return ApiResponse.ok(Map.of(
                "activeConnections", webSocketHandler.getSessionCount(),
                "webSocketEndpoint", "ws://localhost:8005/ws/v1/market"
        ));
    }
}
