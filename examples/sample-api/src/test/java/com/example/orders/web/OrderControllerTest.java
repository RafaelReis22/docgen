package com.example.orders.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Test sources must be ignored by DocGen; this controller must never appear in the docs. */
@RestController
class OrderControllerTest {

    @GetMapping("/should-not-be-documented")
    String probe() {
        return "";
    }
}
