package com.example.orders.service;

import com.example.orders.domain.Order;
import com.example.orders.domain.OrderStatus;
import com.example.orders.dto.CreateOrderRequest;
import com.example.orders.dto.OrderResponse;
import com.example.orders.exception.BusinessException;
import com.example.orders.exception.NotFoundException;
import com.example.orders.repository.CustomerRepository;
import com.example.orders.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Order lifecycle: placement, lookup, cancellation and removal.
 */
@Service
public class OrderService {

    private static final BigDecimal MAX_ORDER_TOTAL = new BigDecimal("50000");

    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;

    public OrderService(OrderRepository orderRepository, CustomerRepository customerRepository) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
    }

    public List<OrderResponse> list(OrderStatus status, int pageSize) {
        return orderRepository.findByStatus(status).stream().limit(pageSize).map(OrderResponse::from).toList();
    }

    public OrderResponse findById(Long id) {
        return OrderResponse.from(load(id));
    }

    /** Creates an order; requests with an already used idempotency key return the original order. */
    @Transactional
    public OrderResponse create(CreateOrderRequest request, String idempotencyKey) {
        var customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new NotFoundException("Customer not found"));
        if (!customer.isActive()) {
            throw new BusinessException("Inactive customers cannot place orders");
        }
        Order order = Order.place(customer, request.items(), idempotencyKey);
        if (order.getTotal().compareTo(MAX_ORDER_TOTAL) > 0) {
            throw new BusinessException("Order total exceeds the 50,000 limit");
        }
        return OrderResponse.from(orderRepository.save(order));
    }

    @Transactional
    public OrderResponse cancel(Long id) {
        Order order = load(id);
        if (order.getStatus() == OrderStatus.SHIPPED) {
            throw new BusinessException("Shipped orders cannot be cancelled");
        }
        order.cancel();
        return OrderResponse.from(order);
    }

    public void delete(Long id) {
        orderRepository.delete(load(id));
    }

    private Order load(Long id) {
        return orderRepository.findById(id).orElseThrow(() -> new NotFoundException("Order not found"));
    }
}
