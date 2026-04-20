package com.exchange.clearing.service;

import com.exchange.clearing.entity.AssetEntity;
import com.exchange.clearing.entity.AssetTransferEntity;
import com.exchange.clearing.repository.AssetRepository;
import com.exchange.clearing.repository.AssetTransferRepository;
import com.exchange.common.event.CancelResultEvent;
import com.exchange.common.event.TradeEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
public class ClearingService {

    private static final Logger log = LoggerFactory.getLogger(ClearingService.class);

    private static final String ASSET_CASH = "USD";
    private static final String ASSET_STOCK = "AAPL";
    private static final String TYPE_FREEZE = "FREEZE";
    private static final String TYPE_UNFREEZE = "UNFREEZE";
    private static final String TYPE_TRADE_BUY = "TRADE_BUY";
    private static final String TYPE_TRADE_SELL = "TRADE_SELL";
    private static final String TYPE_DEPOSIT = "DEPOSIT";

    private final AssetRepository assetRepository;
    private final AssetTransferRepository transferRepository;

    public ClearingService(AssetRepository assetRepository,
                           AssetTransferRepository transferRepository) {
        this.assetRepository = assetRepository;
        this.transferRepository = transferRepository;
    }

    /**
     * Freeze assets for a new order.
     * BUY order: freeze USD (price * quantity)
     * SELL order: freeze AAPL (quantity)
     */
    @Transactional
    public boolean freeze(Long userId, String orderId, String assetCode, BigDecimal amount) {
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }

        AssetEntity asset = assetRepository
                .findByUserIdAndAssetCodeForUpdate(userId, assetCode)
                .orElse(null);

        if (asset == null || asset.getAvailable().compareTo(amount) < 0) {
            log.warn("Insufficient {} for userId={}: available={}, needed={}",
                    assetCode, userId,
                    asset != null ? asset.getAvailable() : BigDecimal.ZERO, amount);
            return false;
        }

        asset.setAvailable(asset.getAvailable().subtract(amount));
        asset.setFrozen(asset.getFrozen().add(amount));
        assetRepository.save(asset);

        recordTransfer(TYPE_FREEZE, userId, assetCode, amount, orderId);
        log.info("Froze {} {} for userId={}, orderId={}", amount, assetCode, userId, orderId);
        return true;
    }

    /**
     * Unfreeze assets when an order is cancelled.
     */
    @Transactional
    public void unfreeze(Long userId, String orderId, String assetCode, BigDecimal amount) {
        if (amount.compareTo(BigDecimal.ZERO) <= 0) return;

        AssetEntity asset = assetRepository
                .findByUserIdAndAssetCodeForUpdate(userId, assetCode)
                .orElse(null);

        if (asset == null) {
            log.error("Asset not found for unfreeze: userId={}, assetCode={}", userId, assetCode);
            return;
        }

        BigDecimal unfreezeAmount = amount.min(asset.getFrozen());
        asset.setFrozen(asset.getFrozen().subtract(unfreezeAmount));
        asset.setAvailable(asset.getAvailable().add(unfreezeAmount));
        assetRepository.save(asset);

        recordTransfer(TYPE_UNFREEZE, userId, assetCode, unfreezeAmount, orderId);
        log.info("Unfroze {} {} for userId={}, orderId={}", unfreezeAmount, assetCode, userId, orderId);
    }

    /**
     * Settle a trade event. Idempotent — safe to call multiple times for the same tradeId.
     * BUY side:  frozen USD → buyer gets AAPL, seller gets USD
     * SELL side: frozen AAPL → seller gets USD, buyer gets AAPL
     */
    @Transactional
    public void settleTrade(TradeEvent event) {
        // Idempotency check
        if (transferRepository.existsByRefIdAndTransferType(event.tradeId, TYPE_TRADE_BUY)) {
            log.warn("Trade {} already settled, skipping", event.tradeId);
            return;
        }

        BigDecimal cashAmount = event.price.multiply(event.quantity);
        BigDecimal stockAmount = event.quantity;

        // Buyer: reduce frozen USD, add AAPL
        deductFrozen(event.buyUserId, ASSET_CASH, cashAmount, event.tradeId);
        credit(event.buyUserId, ASSET_STOCK, stockAmount, event.tradeId);
        recordTransfer(TYPE_TRADE_BUY, event.buyUserId, ASSET_CASH, cashAmount, event.tradeId);

        // Seller: reduce frozen AAPL, add USD
        deductFrozen(event.sellUserId, ASSET_STOCK, stockAmount, event.tradeId);
        credit(event.sellUserId, ASSET_CASH, cashAmount, event.tradeId);
        recordTransfer(TYPE_TRADE_SELL, event.sellUserId, ASSET_STOCK, stockAmount, event.tradeId);

        log.info("Settled trade {}: cashAmount={}, stockAmount={}", event.tradeId, cashAmount, stockAmount);
    }

    public List<AssetEntity> getAssets(Long userId) {
        return assetRepository.findByUserId(userId);
    }

    @Transactional
    public void deposit(Long userId, String assetCode, BigDecimal amount) {
        AssetEntity asset = assetRepository
                .findByUserIdAndAssetCodeForUpdate(userId, assetCode)
                .orElseGet(() -> {
                    AssetEntity newAsset = new AssetEntity();
                    newAsset.setUserId(userId);
                    newAsset.setAssetCode(assetCode);
                    newAsset.setAvailable(BigDecimal.ZERO);
                    newAsset.setFrozen(BigDecimal.ZERO);
                    return newAsset;
                });

        asset.setAvailable(asset.getAvailable().add(amount));
        assetRepository.save(asset);
        recordTransfer(TYPE_DEPOSIT, userId, assetCode, amount, null);
        log.info("Deposited {} {} for userId={}", amount, assetCode, userId);
    }

    private void deductFrozen(Long userId, String assetCode, BigDecimal amount, String refId) {
        AssetEntity asset = assetRepository
                .findByUserIdAndAssetCodeForUpdate(userId, assetCode)
                .orElseThrow(() -> new IllegalStateException(
                        "Asset not found: userId=" + userId + ", assetCode=" + assetCode));

        if (asset.getFrozen().compareTo(amount) < 0) {
            log.warn("Frozen amount insufficient, adjusting: userId={}, asset={}, frozen={}, needed={}",
                    userId, assetCode, asset.getFrozen(), amount);
            amount = asset.getFrozen();
        }
        asset.setFrozen(asset.getFrozen().subtract(amount));
        assetRepository.save(asset);
    }

    private void credit(Long userId, String assetCode, BigDecimal amount, String refId) {
        AssetEntity asset = assetRepository
                .findByUserIdAndAssetCode(userId, assetCode)
                .orElseGet(() -> {
                    AssetEntity newAsset = new AssetEntity();
                    newAsset.setUserId(userId);
                    newAsset.setAssetCode(assetCode);
                    newAsset.setAvailable(BigDecimal.ZERO);
                    newAsset.setFrozen(BigDecimal.ZERO);
                    return newAsset;
                });
        asset.setAvailable(asset.getAvailable().add(amount));
        assetRepository.save(asset);
    }

    private void recordTransfer(String type, Long userId, String assetCode,
                                 BigDecimal amount, String refId) {
        AssetTransferEntity transfer = new AssetTransferEntity();
        transfer.setTransferType(type);
        transfer.setUserId(userId);
        transfer.setAssetCode(assetCode);
        transfer.setAmount(amount);
        transfer.setRefId(refId);
        transferRepository.save(transfer);
    }

    @Transactional
    public void handleCancelResult(CancelResultEvent event) {
        // Unfreeze is handled by order-api's CancelResultConsumer calling our REST endpoint
        // This Kafka consumer is for market-data / push-service fan-out
        log.debug("Cancel result received in clearing: orderId={}", event.orderId);
    }
}
