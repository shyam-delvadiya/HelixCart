package com.helixcart.order.application;

import java.util.List;
import java.util.UUID;

/**
 * Command for creating a new order.
 */
public record CreateOrderCommand(
        UUID customerId,
        String currency,
        String notes,
        List<OrderItemCommand> items
) {
}
