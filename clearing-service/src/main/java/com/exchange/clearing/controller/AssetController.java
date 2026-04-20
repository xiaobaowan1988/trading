package com.exchange.clearing.controller;

import com.exchange.clearing.entity.AssetEntity;
import com.exchange.clearing.service.ClearingService;
import com.exchange.common.ApiResponse;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
public class AssetController {

    private final ClearingService clearingService;

    public AssetController(ClearingService clearingService) {
        this.clearingService = clearingService;
    }

    /** Called by order-api to freeze assets before placing an order. */
    @PostMapping("/internal/assets/freeze")
    public boolean freeze(@RequestBody Map<String, Object> request) {
        Long userId = Long.valueOf(request.get("userId").toString());
        String orderId = request.get("orderId").toString();
        String assetCode = request.get("assetCode").toString();
        BigDecimal amount = new BigDecimal(request.get("amount").toString());
        return clearingService.freeze(userId, orderId, assetCode, amount);
    }

    /** Called by order-api to unfreeze assets after cancellation. */
    @PostMapping("/internal/assets/unfreeze")
    public ApiResponse<Void> unfreeze(@RequestBody Map<String, Object> request) {
        Long userId = Long.valueOf(request.get("userId").toString());
        String orderId = request.get("orderId").toString();
        String assetCode = request.get("assetCode").toString();
        BigDecimal amount = new BigDecimal(request.get("amount").toString());
        clearingService.unfreeze(userId, orderId, assetCode, amount);
        return ApiResponse.ok();
    }

    /** Public endpoint: get user's asset balances. */
    @GetMapping("/api/v1/assets/{userId}")
    public ApiResponse<List<AssetEntity>> getAssets(@PathVariable Long userId) {
        return ApiResponse.ok(clearingService.getAssets(userId));
    }

    /** Admin endpoint: deposit assets for testing. */
    @PostMapping("/api/v1/assets/deposit")
    public ApiResponse<Void> deposit(@RequestBody Map<String, Object> request) {
        Long userId = Long.valueOf(request.get("userId").toString());
        String assetCode = request.get("assetCode").toString();
        BigDecimal amount = new BigDecimal(request.get("amount").toString());
        clearingService.deposit(userId, assetCode, amount);
        return ApiResponse.ok();
    }
}
