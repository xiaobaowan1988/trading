package com.exchange.clearing.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "asset_transfers", indexes = {
        @Index(name = "idx_user_id", columnList = "user_id"),
        @Index(name = "idx_ref_id", columnList = "ref_id")
})
public class AssetTransferEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "transfer_type", nullable = false, length = 20)
    private String transferType;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "asset_code", nullable = false, length = 20)
    private String assetCode;

    @Column(name = "amount", precision = 18, scale = 6, nullable = false)
    private BigDecimal amount;

    @Column(name = "ref_id", length = 36)
    private String refId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    // Getters and setters

    public Long getId() { return id; }
    public String getTransferType() { return transferType; }
    public void setTransferType(String transferType) { this.transferType = transferType; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getAssetCode() { return assetCode; }
    public void setAssetCode(String assetCode) { this.assetCode = assetCode; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getRefId() { return refId; }
    public void setRefId(String refId) { this.refId = refId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
