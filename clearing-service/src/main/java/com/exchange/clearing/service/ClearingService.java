package com.exchange.clearing.service;

import com.exchange.clearing.entity.AssetEntity;
import com.exchange.clearing.entity.AssetTransferEntity;
import com.exchange.clearing.repository.AssetRepository;
import com.exchange.clearing.repository.AssetTransferRepository;
import com.exchange.common.event.TradeEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class ClearingService {

    private static final Logger log = LoggerFactory.getLogger(ClearingService.class);

    static final String ASSET_CASH  = "USD";
    static final String ASSET_STOCK = "AAPL";

    private static final String TYPE_FREEZE      = "FREEZE";
    private static final String TYPE_UNFREEZE    = "UNFREEZE";
    private static final String TYPE_TRADE_BUY   = "TRADE_BUY";
    private static final String TYPE_TRADE_SELL  = "TRADE_SELL";
    private static final String TYPE_DEPOSIT     = "DEPOSIT";

    private final RedisBalanceService redisBalance;
    private final AssetRepository assetRepository;
    private final AssetTransferRepository transferRepository;

    public ClearingService(RedisBalanceService redisBalance,
                           AssetRepository assetRepository,
                           AssetTransferRepository transferRepository) {
        this.redisBalance      = redisBalance;
        this.assetRepository   = assetRepository;
        this.transferRepository = transferRepository;
    }

    // ── Initialisation ────────────────────────────────────────────────────────

    /**
     * Load all MySQL balances into Redis on startup.
     * Called by ClearingApplication before the web server starts accepting requests.
     */
    public void syncBalancesToRedis() {
        List<AssetEntity> all = assetRepository.findAll();
        for (AssetEntity a : all) {
            redisBalance.setAvailable(a.getUserId(), a.getAssetCode(), a.getAvailable());
            redisBalance.setFrozen(a.getUserId(), a.getAssetCode(), a.getFrozen());
        }
        log.info("Synced {} asset rows to Redis", all.size());
    }

    // ── Hot path (called by order-api via Redis directly — see ClearingClient) ─
    // The freeze/unfreeze Lua scripts live in RedisBalanceService and are called
    // directly from order-api via shared Redis.  ClearingService only needs to
    // log the audit trail asynchronously.

    /**
     * Called by AssetController REST endpoint (legacy / admin path).
     * The order-api hot path bypasses HTTP and calls Redis Lua directly.
     */
    public boolean freeze(Long userId, String orderId, String assetCode, BigDecimal amount) {
        boolean ok = redisBalance.freeze(userId, assetCode, amount);
        if (ok) {
            persistTransferAsync(TYPE_FREEZE, userId, assetCode, amount, orderId);
        }
        return ok;
    }

    public void unfreeze(Long userId, String orderId, String assetCode, BigDecimal amount) {
        BigDecimal actual = redisBalance.unfreeze(userId, assetCode, amount);
        if (actual.compareTo(BigDecimal.ZERO) > 0) {
            persistTransferAsync(TYPE_UNFREEZE, userId, assetCode, actual, orderId);
        }
    }

    // ── Trade settlement (Kafka consumer path) ────────────────────────────────

    /**
     * Settle a trade. Redis is updated synchronously in one round-trip (O(1)).
     * MySQL audit log is written asynchronously.
     */
    @Transactional
    public void settleTrade(TradeEvent event) {
        // Idempotency guard: if the MySQL audit row already exists, skip
        if (transferRepository.existsByRefIdAndTransferType(event.tradeId, TYPE_TRADE_BUY)) {
            log.warn("Trade {} already settled, skipping", event.tradeId);
            return;
        }

        BigDecimal cash  = event.price.multiply(event.quantity);
        BigDecimal stock = event.quantity;

        // Single Lua round-trip — atomically move funds between four balance slots
        redisBalance.settleTrade(
                event.buyUserId, event.sellUserId,
                ASSET_CASH, ASSET_STOCK, event.price, stock);

        // Async MySQL audit
        persistTransferAsync(TYPE_TRADE_BUY,  event.buyUserId,  ASSET_CASH,  cash,  event.tradeId);
        persistTransferAsync(TYPE_TRADE_SELL, event.sellUserId, ASSET_STOCK, stock, event.tradeId);

        // Also update the MySQL asset table asynchronously for balance snapshots/reporting
        updateMysqlBalancesAsync(event.buyUserId,  event.sellUserId, cash, stock);

        log.info("Settled trade {}: cash={}, stock={}", event.tradeId, cash, stock);
    }

    // ── Admin / query ─────────────────────────────────────────────────────────

    /** Returns balances from Redis (authoritative source). */
    public List<AssetEntity> getAssets(Long userId) {
        // Return live Redis values merged onto JPA entities for the REST response
        List<AssetEntity> entities = assetRepository.findByUserId(userId);
        for (AssetEntity e : entities) {
            e.setAvailable(redisBalance.getAvailable(userId, e.getAssetCode()));
            e.setFrozen(redisBalance.getFrozen(userId, e.getAssetCode()));
        }
        return entities;
    }

    @Transactional
    public void deposit(Long userId, String assetCode, BigDecimal amount) {
        AssetEntity asset = assetRepository.findByUserIdAndAssetCode(userId, assetCode)
                .orElseGet(() -> {
                    AssetEntity a = new AssetEntity();
                    a.setUserId(userId);
                    a.setAssetCode(assetCode);
                    a.setAvailable(BigDecimal.ZERO);
                    a.setFrozen(BigDecimal.ZERO);
                    return a;
                });
        asset.setAvailable(asset.getAvailable().add(amount));
        assetRepository.save(asset);

        // Reflect deposit in Redis
        redisBalance.setAvailable(userId, assetCode, asset.getAvailable());
        persistTransferAsync(TYPE_DEPOSIT, userId, assetCode, amount, null);
        log.info("Deposited {} {} for userId={}", amount, assetCode, userId);
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    @Async("auditExecutor")
    protected void persistTransferAsync(String type, Long userId, String assetCode,
                                        BigDecimal amount, String refId) {
        AssetTransferEntity t = new AssetTransferEntity();
        t.setTransferType(type);
        t.setUserId(userId);
        t.setAssetCode(assetCode);
        t.setAmount(amount);
        t.setRefId(refId);
        transferRepository.save(t);
    }

    @Async("auditExecutor")
    protected void updateMysqlBalancesAsync(long buyUserId, long sellUserId,
                                            BigDecimal cash, BigDecimal stock) {
        // Best-effort sync of MySQL snapshot (eventual consistency).
        // On restart, syncBalancesToRedis() re-hydrates Redis from MySQL,
        // so we must keep MySQL reasonably fresh.
        updateMysqlAsset(buyUserId,  ASSET_CASH,  cash.negate(), BigDecimal.ZERO);
        updateMysqlAsset(sellUserId, ASSET_CASH,  cash,          BigDecimal.ZERO);
        updateMysqlAsset(sellUserId, ASSET_STOCK, stock.negate(), BigDecimal.ZERO);
        updateMysqlAsset(buyUserId,  ASSET_STOCK, stock,          BigDecimal.ZERO);
    }

    @Transactional
    protected void updateMysqlAsset(long userId, String assetCode,
                                    BigDecimal availableDelta, BigDecimal frozenDelta) {
        assetRepository.findByUserIdAndAssetCode(userId, assetCode).ifPresent(a -> {
            a.setAvailable(a.getAvailable().add(availableDelta));
            a.setFrozen(a.getFrozen().add(frozenDelta));
            assetRepository.save(a);
        });
    }
}
