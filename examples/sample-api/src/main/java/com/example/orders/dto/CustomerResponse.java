package com.example.orders.dto;

import com.example.orders.domain.Customer;
import jakarta.validation.constraints.Email;

public record CustomerResponse(Long id, String name, @Email String email) {

    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(customer.getId(), customer.getName(), customer.getEmail());
    }
}
