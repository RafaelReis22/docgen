package com.example.orders.web;

import com.example.orders.dto.CustomerResponse;
import com.example.orders.service.CustomerService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/customers/")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    /** Returns a customer profile. */
    @RequestMapping(value = "{id}", method = RequestMethod.GET)
    public CustomerResponse get(@PathVariable Long id) {
        return customerService.get(id);
    }
}
