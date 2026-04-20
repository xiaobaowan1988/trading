package com.exchange.clearing.service;

import com.exchange.common.redis.BalanceKeyUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

/**
 * All balance mutations go through atomic Lua scripts on a single Redis node.
 * Scripts use INCRBY (integer arithmetic) on values scaled by 10^6,
 * so there is zero floating-point error.
 */
@Service
public class RedisBalanceService {

    private static final Logger log = LoggerFactory.getLogger(RedisBalanceService.class);

    // Returns 1 on success, 0 if insufficient balance.
    // KEYS[1]=availableKey  KEYS[2]=frozenKey  ARGV[1]=scaledAmount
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

    // Returns actual unfrozen scaled amount (may be less than requested if frozen < requested).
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

    // Atomic trade settlement in one round-trip.
    // KEYS[1]=buyerFrozenCash  KEYS[2]=sellerAvailCash
    // KEYS[3]=sellerFrozenStock KEYS[4]=buyerAvailStock
    // ARGV[1]=scaledCash  ARGV[2]=scaledStock
    private static final DefaultRedisScript<Long> SETTLE_SCRIPT = new DefaultRedisScript<>("""
            redis.call('INCRBY', KEYS[1], -ARGV[1])
            redis.call('INCRBY', KEYS[2],  ARGV[1])
            redis.call('INCRBY', KEYS[3], -ARGV[2])
            redis.call('INCRBY', KEYS[4],  ARGV[2])
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;

    public RedisBalanceService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * Atomically move {@code amount} from available → frozen.
     * @return true if successful, false if insufficient balance
     */
    public boolean freeze(long userId, String assetCode, BigDecimal amount) {
        long scaled = BalanceKeyUtil.toScaled(amount);
        Long result = redis.execute(FREEZE_SCRIPT,
                List.of(BalanceKeyUtil.availableKey(userId, assetCode),
                        BalanceKeyUtil.frozenKey(userId, assetCode)),
                String.valueOf(scaled));
        boolean ok = Long.valueOf(1L).equals(result);
        if (!ok) {
            log.warn("freeze failed: userId={} asset={} amount={}", userId, assetCode, amount);
        }
        return ok;
    }

    /**
     * Atomically move {@code amount} from frozen → available.
     * @return actual amount unfrozen (≤ requested, capped at current frozen balance)
     */
    public BigDecimal unfreeze(long userId, String assetCode, BigDecimal amount) {
        long scaled = BalanceKeyUtil.toScaled(amount);
        Long actual = redis.execute(UNFREEZE_SCRIPT,
                List.of(BalanceKeyUtil.frozenKey(userId, assetCode),
                        BalanceKeyUtil.availableKey(userId, assetCode)),
                String.valueOf(scaled));
        return BalanceKeyUtil.fromScaled(actual == null ? 0L : actual);
    }

    /**
     * Settle one trade: deduct buyer's frozen cash + seller's frozen stock,
     * credit seller's available cash + buyer's available stock.
     * Single round-trip — O(1).
     */
    public void settleTrade(long buyUserId, long sellUserId,
                            String cashAsset, String stockAsset,
                            BigDecimal price, BigDecimal quantity) {
        long cashScaled  = BalanceKeyUtil.toScaled(price.multiply(quantity));
        long stockScaled = BalanceKeyUtil.toScaled(quantity);
        redis.execute(SETTLE_SCRIPT,
                List.of(
                        BalanceKeyUtil.frozenKey(buyUserId,  cashAsset),
                        BalanceKeyUtil.availableKey(sellUserId, cashAsset),
                        BalanceKeyUtil.frozenKey(sellUserId, stockAsset),
                        BalanceKeyUtil.availableKey(buyUserId,  stockAsset)
                ),
                String.valueOf(cashScaled),
                String.valueOf(stockScaled));
    }

    // ── balance initialisation (called on startup and deposit) ──────────────

    public void setAvailable(long userId, String assetCode, BigDecimal amount) {
        redis.opsForValue().set(
                BalanceKeyUtil.availableKey(userId, assetCode),
                String.valueOf(BalanceKeyUtil.toScaled(amount)));
    }

    public void setFrozen(long userId, String assetCode, BigDecimal amount) {
        redis.opsForValue().set(
                BalanceKeyUtil.frozenKey(userId, assetCode),
                String.valueOf(BalanceKeyUtil.toScaled(amount)));
    }

    public BigDecimal getAvailable(long userId, String assetCode) {
        String v = redis.opsForValue().get(BalanceKeyUtil.availableKey(userId, assetCode));
        return BalanceKeyUtil.fromScaledString(v);
    }

    public BigDecimal getFrozen(long userId, String assetCode) {
        String v = redis.opsForValue().get(BalanceKeyUtil.frozenKey(userId, assetCode));
        return BalanceKeyUtil.fromScaledString(v);
    }
}
