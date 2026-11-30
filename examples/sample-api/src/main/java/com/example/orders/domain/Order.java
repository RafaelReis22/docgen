package com.example.orders.domain;

import com.example.orders.dto.OrderItemRequest;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
public class Order {

    @Id
    @GeneratedValue
    private Long id;

    @ManyToOne
    private Customer customer;

    @OneToMany(mappedBy = "order")
    private List<OrderItem> items = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    private OrderStatus status;

    private BigDecimal total;

    /** Key supplied by the client to make order placement idempotent. */
    private String idempotencyKey;

    private Instant createdAt;

    public static Order place(Customer customer, List<OrderItemRequest> items, String idempotencyKey) {
        Order order = new Order();
        order.customer = customer;
        order.status = OrderStatus.PLACED;
        order.idempotencyKey = idempotencyKey;
        order.createdAt = Instant.now();
        order.total = BigDecimal.ZERO;
        return order;
    }

    public void cancel() {
        this.status = OrderStatus.CANCELLED;
    }

    public Long getId() {
        return id;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public List<OrderItem> getItems() {
        return items;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
