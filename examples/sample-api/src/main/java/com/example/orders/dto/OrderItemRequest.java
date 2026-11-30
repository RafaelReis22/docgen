package com.example.orders.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record OrderItemRequest(
        @NotBlank @Pattern(regexp = "^[A-Z]{3}-\\d{4}$") String sku,
        @Min(1) int quantity) {
}
