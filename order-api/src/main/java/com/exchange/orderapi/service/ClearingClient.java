package com.exchange.orderapi.service;

import com.exchange.common.enums.Direction;
import com.exchange.common.redis.BalanceKeyUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

/**
 * Asset freeze / unfreeze via direct Redis Lua scripts.
 *
 * Replaces the original synchronous HTTP call to clearing-service (~20-50 ms)
 * with a single Redis round-trip (~0.2-0.5 ms).
 *
 * Correctness guarantee: clearing-service populates and owns the Redis balance
 * keys on startup (MySQL → Redis sync). order-api only mutates them through
 * these atomic scripts; the authoritative record is always Redis, with MySQL
 * updated asynchronously by clearing-service's Kafka consumers.
 */
@Service
public class ClearingClient {

    private static final Logger log = LoggerFactory.getLogger(ClearingClient.class);

    // KEYS[1]=availableKey  KEYS[2]=frozenKey  ARGV[1]=scaledAmount
    // Returns 1 on success, 0 if insufficient balance.
    private static final DefaultRedisScript<Long> FREEZE_SCRIPT = new DefaultRedisScript<>("""
            local avail = redis.call('GET', KEYS[1])
            if avail == false then return 0 end
            local amount = tonumber(ARGV[1])
            local available = tonumber(avail)
            if available < amount then return 0 end
            redis.call('INCRBY', KEYS[1], -amount)
            redis.call('INCRBY', KEYS[2],  amount)
            return 1
            """, Long.class);

    // KEYS[1]=frozenKey  KEYS[2]=availableKey  ARGV[1]=scaledAmount
    private static final DefaultRedisScript<Long> UNFREEZE_SCRIPT = new DefaultRedisScript<>("""
            local frozen = redis.call('GET', KEYS[1])
            if frozen == false then return 0 end
            local amount = math.min(tonumber(ARGV[1]), tonumber(frozen))
            if amount <= 0 then return 0 end
            redis.call('INCRBY', KEYS[1], -amount)
            redis.call('INCRBY', KEYS[2],  amount)
            return amount
            """, Long.class);

    private final StringRedisTemplate redis;

    public ClearingClient(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * Freeze the asset required by this order.
     * BUY  order → freeze USD  (price × quantity)
     * SELL order → freeze AAPL (quantity)
     *
     * @return true if frozen successfully, false if insufficient balance
     */
    public boolean freezeAssets(Long userId, String orderId,
                                 Direction direction, BigDecimal price, BigDecimal quantity) {
        String assetCode = direction == Direction.BUY ? "USD" : "AAPL";
        BigDecimal amount = direction == Direction.BUY
                ? price.multiply(quantity) : quantity;

        long scaled = BalanceKeyUtil.toScaled(amount);

        Long result = redis.execute(FREEZE_SCRIPT,
                List.of(BalanceKeyUtil.availableKey(userId, assetCode),
                        BalanceKeyUtil.frozenKey(userId, assetCode)),
                String.valueOf(scaled));

        boolean ok = Long.valueOf(1L).equals(result);
        if (!ok) {
            log.warn("Freeze failed: userId={} orderId={} asset={} amount={}",
                    userId, orderId, assetCode, amount);
        } else {
            log.debug("Frozen {} {} for orderId={}", amount, assetCode, orderId);
        }
        return ok;
    }

    /**
     * Unfreeze the remaining locked amount when an order is cancelled.
     * Called after the trading engine confirms cancellation.
     */
    public void unfreezeAssets(Long userId, String orderId,
                                Direction direction, BigDecimal remainingQty, BigDecimal price) {
        String assetCode = direction == Direction.BUY ? "USD" : "AAPL";
        BigDecimal amount = direction == Direction.BUY
                ? price.multiply(remainingQty) : remainingQty;

        long scaled = BalanceKeyUtil.toScaled(amount);

        redis.execute(UNFREEZE_SCRIPT,
                List.of(BalanceKeyUtil.frozenKey(userId, assetCode),
                        BalanceKeyUtil.availableKey(userId, assetCode)),
                String.valueOf(scaled));

        log.debug("Unfrozen {} {} for orderId={}", amount, assetCode, orderId);
    }
}
