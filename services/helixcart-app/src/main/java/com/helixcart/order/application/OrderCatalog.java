package com.helixcart.order.application;

import com.helixcart.order.domain.Order;
import com.helixcart.order.domain.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.util.UUID;

/**
 * Public application port for order lifecycle use cases.
 *
 * <p>Other modules may depend on this interface instead of reaching into order
 * persistence entities or repositories directly.
 */
public interface OrderCatalog {

    Order create(CreateOrderCommand command);

    Order get(UUID orderId);

    Optional<Order> findByOrderNumber(String orderNumber);

    Order transitionStatus(UUID orderId, OrderStatus targetStatus);

    Page<Order> search(UUID customerId, OrderStatus status, Pageable pageable);
}
