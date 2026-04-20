package com.exchange.engine.controller;

import com.exchange.common.ApiResponse;
import com.exchange.engine.engine.MatchingEngine;
import com.exchange.engine.service.SequencerService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/engine")
public class EngineController {

    private final MatchingEngine matchingEngine;
    private final SequencerService sequencerService;

    public EngineController(MatchingEngine matchingEngine, SequencerService sequencerService) {
        this.matchingEngine = matchingEngine;
        this.sequencerService = sequencerService;
    }

    @GetMapping("/orderbook")
    public ApiResponse<Map<String, Object>> getOrderBook(
            @RequestParam(defaultValue = "20") int levels) {
        return ApiResponse.ok(matchingEngine.getOrderBookSnapshot(levels));
    }

    @GetMapping("/status")
    public ApiResponse<Map<String, Object>> getStatus() {
        return ApiResponse.ok(Map.of(
                "lastSequenceId", matchingEngine.getLastSequenceId(),
                "currentSequence", sequencerService.currentSequence()
        ));
    }
}
