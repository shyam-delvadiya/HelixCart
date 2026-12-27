package com.helixcart.order.domain;

import com.helixcart.common.exception.BusinessException;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Order aggregate domain model.
 *
 * <p>This class is framework-free and enforces core order invariants regardless
 * of persistence or transport adapters.
 */
public class Order {

    private final UUID id;
    private final String orderNumber;
    private final UUID customerId;
    private final OrderStatus status;
    private final BigDecimal totalAmount;
    private final String currency;
    private final String notes;
    private final List<OrderItem> items;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;

    public Order(
            UUID id,
            String orderNumber,
            UUID customerId,
            OrderStatus status,
            BigDecimal totalAmount,
            String currency,
            String notes,
            List<OrderItem> items,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt) {
        if (orderNumber == null || orderNumber.isBlank()) {
            throw new BusinessException("INVALID_ORDER_NUMBER", "Order number is required");
        }
        if (customerId == null) {
            throw new BusinessException("INVALID_ORDER_CUSTOMER", "Customer id is required");
        }
        if (items == null || items.isEmpty()) {
            throw new BusinessException("EMPTY_ORDER_ITEMS", "Order must contain at least one item");
        }
        if (totalAmount == null || totalAmount.signum() < 0) {
            throw new BusinessException("INVALID_ORDER_TOTAL", "Order total amount must be zero or greater");
        }
        String normalizedCurrency = currency == null || currency.isBlank()
                ? "USD"
                : currency.trim().toUpperCase();
        if (normalizedCurrency.length() != 3) {
            throw new BusinessException("INVALID_ORDER_CURRENCY", "Currency must be a 3-letter ISO code");
        }

        this.id = id;
        this.orderNumber = orderNumber.trim();
        this.customerId = customerId;
        this.status = Objects.requireNonNullElse(status, OrderStatus.PENDING);
        this.totalAmount = totalAmount;
        this.currency = normalizedCurrency;
        this.notes = notes;
        this.items = List.copyOf(items);
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID id() {
        return id;
    }

    public String orderNumber() {
        return orderNumber;
    }

    public UUID customerId() {
        return customerId;
    }

    public OrderStatus status() {
        return status;
    }

    public BigDecimal totalAmount() {
        return totalAmount;
    }

    public String currency() {
        return currency;
    }

    public String notes() {
        return notes;
    }

    public List<OrderItem> items() {
        return items;
    }

    public OffsetDateTime createdAt() {
        return createdAt;
    }

    public OffsetDateTime updatedAt() {
        return updatedAt;
    }
}
