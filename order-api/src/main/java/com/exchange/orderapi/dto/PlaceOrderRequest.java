package com.exchange.orderapi.dto;

import com.exchange.common.enums.Direction;
import com.exchange.common.enums.OrderType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public class PlaceOrderRequest {

    @NotNull
    private Direction direction;

    @NotNull
    private OrderType type;

    @DecimalMin(value = "0.000001", message = "Price must be positive")
    private BigDecimal price;

    @NotNull
    @DecimalMin(value = "0.000001", message = "Quantity must be positive")
    private BigDecimal quantity;

    public Direction getDirection() { return direction; }
    public void setDirection(Direction direction) { this.direction = direction; }

    public OrderType getType() { return type; }
    public void setType(OrderType type) { this.type = type; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }

    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
}
