package com.example.orders.dto;

import com.example.orders.domain.Order;
import com.example.orders.domain.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderResponse(Long id, OrderStatus status, BigDecimal total, Instant createdAt) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(order.getId(), order.getStatus(), order.getTotal(), order.getCreatedAt());
    }
}
