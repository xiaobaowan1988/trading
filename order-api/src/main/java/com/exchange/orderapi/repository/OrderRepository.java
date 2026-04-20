package com.exchange.orderapi.repository;

import com.exchange.common.enums.OrderStatus;
import com.exchange.orderapi.entity.OrderEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<OrderEntity, String> {

    Page<OrderEntity> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Optional<OrderEntity> findByIdAndUserId(String id, Long userId);

    @Modifying
    @Query("""
            UPDATE OrderEntity o SET
                o.filledQuantity = :filledQuantity,
                o.status = :status,
                o.updatedAt = CURRENT_TIMESTAMP
            WHERE o.id = :orderId
              AND o.status NOT IN ('FULLY_FILLED', 'CANCELLED', 'REJECTED')
            """)
    int updateOrderFill(@Param("orderId") String orderId,
                        @Param("filledQuantity") BigDecimal filledQuantity,
                        @Param("status") OrderStatus status);

    @Modifying
    @Query("""
            UPDATE OrderEntity o SET
                o.status = :status,
                o.updatedAt = CURRENT_TIMESTAMP
            WHERE o.id = :orderId AND o.userId = :userId
              AND o.status NOT IN ('FULLY_FILLED', 'CANCELLED', 'REJECTED')
            """)
    int updateOrderStatus(@Param("orderId") String orderId,
                          @Param("userId") Long userId,
                          @Param("status") OrderStatus status);
}
