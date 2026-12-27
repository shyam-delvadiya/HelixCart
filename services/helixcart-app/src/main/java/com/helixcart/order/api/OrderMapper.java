package com.helixcart.order.api;

import com.helixcart.order.application.CreateOrderCommand;
import com.helixcart.order.application.OrderItemCommand;
import com.helixcart.order.domain.Order;
import com.helixcart.order.domain.OrderItem;

import java.util.List;

/**
 * Stateless mapper between Order API DTOs and domain/application models.
 */
final class OrderMapper {

    private OrderMapper() {
    }

    static CreateOrderCommand toCommand(CreateOrderRequest request) {
        List<OrderItemCommand> items = request.items().stream()
                .map(item -> new OrderItemCommand(item.productId(), item.quantity()))
                .toList();
        return new CreateOrderCommand(
                request.customerId(),
                request.currency(),
                request.notes(),
                items);
    }

    static OrderResponse toResponse(Order order) {
        List<OrderItemResponse> items = order.items().stream()
                .map(OrderMapper::toItemResponse)
                .toList();
        return new OrderResponse(
                order.id(),
                order.orderNumber(),
                order.customerId(),
                order.status(),
                order.totalAmount(),
                order.currency(),
                order.notes(),
                items,
                order.createdAt(),
                order.updatedAt());
    }

    private static OrderItemResponse toItemResponse(OrderItem item) {
        return new OrderItemResponse(
                item.id(),
                item.productId(),
                item.sku(),
                item.productName(),
                item.quantity(),
                item.unitPrice(),
                item.totalPrice(),
                item.createdAt());
    }
}
