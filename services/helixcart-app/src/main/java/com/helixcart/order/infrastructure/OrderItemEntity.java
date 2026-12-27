package com.helixcart.order.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * JPA mapping for the {@code order_items} table.
 *
 * <p>Stores {@code product_id} as a plain UUID rather than mapping a JPA
 * relationship to Catalog's entity so the Order module remains independent
 * from Catalog persistence internals.
 */
@Entity
@Table(name = "order_items")
class OrderItemEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private OrderEntity order;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(nullable = false, length = 100)
    private String sku;

    @Column(name = "product_name", nullable = false)
    private String productName;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice;

    @Column(name = "total_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalPrice;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    static OrderItemEntity create(
            OrderEntity order,
            UUID productId,
            String sku,
            String productName,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal totalPrice) {
        OrderItemEntity entity = new OrderItemEntity();
        entity.id = UUID.randomUUID();
        entity.order = order;
        entity.productId = productId;
        entity.sku = sku;
        entity.productName = productName;
        entity.quantity = quantity;
        entity.unitPrice = unitPrice;
        entity.totalPrice = totalPrice;
        return entity;
    }

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = OffsetDateTime.now();
        }
    }

    UUID getId() {
        return id;
    }

    UUID getProductId() {
        return productId;
    }

    String getSku() {
        return sku;
    }

    String getProductName() {
        return productName;
    }

    int getQuantity() {
        return quantity;
    }

    BigDecimal getUnitPrice() {
        return unitPrice;
    }

    BigDecimal getTotalPrice() {
        return totalPrice;
    }

    OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
