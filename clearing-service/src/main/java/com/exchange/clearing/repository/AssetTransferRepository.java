package com.exchange.clearing.repository;

import com.exchange.clearing.entity.AssetTransferEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AssetTransferRepository extends JpaRepository<AssetTransferEntity, Long> {

    boolean existsByRefIdAndTransferType(String refId, String transferType);
}
