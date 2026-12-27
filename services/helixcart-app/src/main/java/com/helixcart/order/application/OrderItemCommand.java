package com.helixcart.order.application;

import java.util.UUID;

/**
 * Line-item input command for creating an order.
 */
public record OrderItemCommand(UUID productId, int quantity) {
}
