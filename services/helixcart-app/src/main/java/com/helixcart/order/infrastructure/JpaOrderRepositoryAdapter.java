package com.helixcart.order.infrastructure;

import com.helixcart.common.exception.ResourceNotFoundException;
import com.helixcart.order.application.NewOrder;
import com.helixcart.order.application.OrderRepository;
import com.helixcart.order.application.ResolvedOrderItem;
import com.helixcart.order.domain.Order;
import com.helixcart.order.domain.OrderItem;
import com.helixcart.order.domain.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * JPA implementation of the Order persistence port.
 */
@Repository
class JpaOrderRepositoryAdapter implements OrderRepository {

    private final JpaOrderRepository orderRepository;

    JpaOrderRepositoryAdapter(JpaOrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Override
    public Order save(NewOrder order) {
        OrderEntity entity = OrderEntity.create(
                order.orderNumber(),
                order.customerId(),
                order.status(),
                order.totalAmount(),
                order.currency(),
                order.notes());

        for (ResolvedOrderItem item : order.items()) {
            entity.addItem(OrderItemEntity.create(
                    entity,
                    item.productId(),
                    item.sku(),
                    item.productName(),
                    item.quantity(),
                    item.unitPrice(),
                    item.totalPrice()));
        }

        return toDomain(orderRepository.save(entity));
    }

    @Override
    public Order updateStatus(UUID orderId, OrderStatus status) {
        OrderEntity entity = orderRepository.findWithItemsById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId.toString()));
        entity.setStatus(status);
        return toDomain(orderRepository.save(entity));
    }

    @Override
    public Optional<Order> findById(UUID orderId) {
        return orderRepository.findWithItemsById(orderId).map(this::toDomain);
    }

    @Override
    public Optional<Order> findByOrderNumber(String orderNumber) {
        return orderRepository.findWithItemsByOrderNumberIgnoreCase(orderNumber).map(this::toDomain);
    }

    @Override
    public Page<Order> search(UUID customerId, OrderStatus status, Pageable pageable) {
        Page<UUID> idPage = orderRepository.searchIds(customerId, status, pageable);
        if (idPage.isEmpty()) {
            return Page.empty(pageable);
        }

        Map<UUID, OrderEntity> entitiesById = orderRepository.findWithItemsByIdIn(idPage.getContent()).stream()
                .collect(Collectors.toMap(OrderEntity::getId, Function.identity()));

        List<Order> orderedResults = idPage.getContent().stream()
                .map(entitiesById::get)
                .filter(Objects::nonNull)
                .map(this::toDomain)
                .toList();

        return new PageImpl<>(orderedResults, pageable, idPage.getTotalElements());
    }

    private Order toDomain(OrderEntity entity) {
        List<OrderItem> items = entity.getItems().stream()
                .map(item -> new OrderItem(
                        item.getId(),
                        item.getProductId(),
                        item.getSku(),
                        item.getProductName(),
                        item.getQuantity(),
                        item.getUnitPrice(),
                        item.getTotalPrice(),
                        item.getCreatedAt()))
                .toList();

        return new Order(
                entity.getId(),
                entity.getOrderNumber(),
                entity.getCustomerId(),
                entity.getStatus(),
                entity.getTotalAmount(),
                entity.getCurrency(),
                entity.getNotes(),
                items,
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
