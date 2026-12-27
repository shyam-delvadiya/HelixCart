package com.helixcart.order.application;

import com.helixcart.order.domain.Order;
import com.helixcart.order.domain.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port for the Order module.
 */
public interface OrderRepository {

    Order save(NewOrder order);

    Order updateStatus(UUID orderId, OrderStatus status);

    Optional<Order> findById(UUID orderId);

    Optional<Order> findByOrderNumber(String orderNumber);

    Page<Order> search(UUID customerId, OrderStatus status, Pageable pageable);
}
