package com.exchange.clearing.repository;

import com.exchange.clearing.entity.AssetEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AssetRepository extends JpaRepository<AssetEntity, Long> {

    List<AssetEntity> findByUserId(Long userId);

    Optional<AssetEntity> findByUserIdAndAssetCode(Long userId, String assetCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM AssetEntity a WHERE a.userId = :userId AND a.assetCode = :assetCode")
    Optional<AssetEntity> findByUserIdAndAssetCodeForUpdate(
            @Param("userId") Long userId,
            @Param("assetCode") String assetCode);
}
