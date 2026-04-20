package com.exchange.orderapi.dto;

import com.exchange.common.enums.Direction;
import com.exchange.common.enums.OrderStatus;
import com.exchange.common.enums.OrderType;
import com.exchange.orderapi.entity.OrderEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class OrderResponse {

    private String id;
    private Long userId;
    private OrderType type;
    private Direction direction;
    private BigDecimal price;
    private BigDecimal quantity;
    private BigDecimal filledQuantity;
    private BigDecimal remainingQuantity;
    private OrderStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static OrderResponse from(OrderEntity entity) {
        OrderResponse r = new OrderResponse();
        r.id = entity.getId();
        r.userId = entity.getUserId();
        r.type = entity.getType();
        r.direction = entity.getDirection();
        r.price = entity.getPrice();
        r.quantity = entity.getQuantity();
        r.filledQuantity = entity.getFilledQuantity();
        r.remainingQuantity = entity.getQuantity().subtract(entity.getFilledQuantity());
        r.status = entity.getStatus();
        r.createdAt = entity.getCreatedAt();
        r.updatedAt = entity.getUpdatedAt();
        return r;
    }

    // Getters

    public String getId() { return id; }
    public Long getUserId() { return userId; }
    public OrderType getType() { return type; }
    public Direction getDirection() { return direction; }
    public BigDecimal getPrice() { return price; }
    public BigDecimal getQuantity() { return quantity; }
    public BigDecimal getFilledQuantity() { return filledQuantity; }
    public BigDecimal getRemainingQuantity() { return remainingQuantity; }
    public OrderStatus getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
