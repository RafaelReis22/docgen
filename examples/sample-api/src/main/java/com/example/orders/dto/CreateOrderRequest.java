package com.example.orders.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Payload to place an order.
 *
 * @param customerId the customer placing the order
 * @param items      at least one item, at most 50
 */
public record CreateOrderRequest(
        @NotNull Long customerId,
        @NotEmpty @Size(max = 50) List<@Valid OrderItemRequest> items,
        @Size(max = 500) String notes) {
}
