package com.exchange.orderapi.service;

import com.exchange.common.enums.Direction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.Map;

@Service
public class ClearingClient {

    private static final Logger log = LoggerFactory.getLogger(ClearingClient.class);

    private final WebClient webClient;

    public ClearingClient(@Value("${clearing.service.url:http://localhost:8003}") String clearingUrl) {
        this.webClient = WebClient.builder().baseUrl(clearingUrl).build();
    }

    public boolean freezeAssets(Long userId, String orderId, Direction direction,
                                 BigDecimal price, BigDecimal quantity) {
        try {
            // For BUY: freeze USD (price * quantity)
            // For SELL: freeze AAPL (quantity)
            String assetCode = direction == Direction.BUY ? "USD" : "AAPL";
            BigDecimal amount = direction == Direction.BUY
                    ? price.multiply(quantity) : quantity;

            Map<String, Object> request = Map.of(
                    "userId", userId,
                    "orderId", orderId,
                    "assetCode", assetCode,
                    "amount", amount,
                    "direction", direction.name()
            );

            Boolean result = webClient.post()
                    .uri("/internal/assets/freeze")
                    .bodyValue(request)
                    .retrieve()
                    .bodyToMono(Boolean.class)
                    .onErrorResume(e -> {
                        log.error("Freeze request failed for userId={}, orderId={}: {}", userId, orderId, e.getMessage());
                        return Mono.just(false);
                    })
                    .block();

            return Boolean.TRUE.equals(result);
        } catch (Exception e) {
            log.error("ClearingClient.freezeAssets failed", e);
            return false;
        }
    }

    public void unfreezeAssets(Long userId, String orderId, Direction direction,
                                BigDecimal remainingQuantity, BigDecimal price) {
        try {
            String assetCode = direction == Direction.BUY ? "USD" : "AAPL";
            BigDecimal amount = direction == Direction.BUY
                    ? price.multiply(remainingQuantity) : remainingQuantity;

            Map<String, Object> request = Map.of(
                    "userId", userId,
                    "orderId", orderId,
                    "assetCode", assetCode,
                    "amount", amount
            );

            webClient.post()
                    .uri("/internal/assets/unfreeze")
                    .bodyValue(request)
                    .retrieve()
                    .bodyToMono(Void.class)
                    .onErrorResume(e -> {
                        log.error("Unfreeze failed for orderId={}: {}", orderId, e.getMessage());
                        return Mono.empty();
                    })
                    .block();
        } catch (Exception e) {
            log.error("ClearingClient.unfreezeAssets failed", e);
        }
    }
}
