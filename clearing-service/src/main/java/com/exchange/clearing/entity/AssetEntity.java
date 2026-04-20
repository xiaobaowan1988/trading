package com.exchange.clearing.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "assets",
       uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "asset_code"}))
public class AssetEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "asset_code", nullable = false, length = 20)
    private String assetCode;

    @Column(name = "available", precision = 18, scale = 6, nullable = false)
    private BigDecimal available = BigDecimal.ZERO;

    @Column(name = "frozen", precision = 18, scale = 6, nullable = false)
    private BigDecimal frozen = BigDecimal.ZERO;

    @Version
    @Column(name = "version")
    private Long version;

    // Getters and setters

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public String getAssetCode() { return assetCode; }
    public void setAssetCode(String assetCode) { this.assetCode = assetCode; }

    public BigDecimal getAvailable() { return available; }
    public void setAvailable(BigDecimal available) { this.available = available; }

    public BigDecimal getFrozen() { return frozen; }
    public void setFrozen(BigDecimal frozen) { this.frozen = frozen; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    public BigDecimal getTotal() {
        return available.add(frozen);
    }
}
