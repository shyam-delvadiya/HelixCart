package com.helixcart.order.domain;

import com.helixcart.common.exception.BusinessException;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Order line item domain model.
 *
 * <p>SKU, product name, and unit price are snapshotted at order-creation time
 * so later catalog edits never alter historical orders.
 */
public class OrderItem {

    private final UUID id;
    private final UUID productId;
    private final String sku;
    private final String productName;
    private final int quantity;
    private final BigDecimal unitPrice;
    private final BigDecimal totalPrice;
    private final OffsetDateTime createdAt;

    public OrderItem(
            UUID id,
            UUID productId,
            String sku,
            String productName,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal totalPrice,
            OffsetDateTime createdAt) {
        if (productId == null) {
            throw new BusinessException("INVALID_ORDER_ITEM_PRODUCT", "Order item product id is required");
        }
        if (sku == null || sku.isBlank()) {
            throw new BusinessException("INVALID_ORDER_ITEM_SKU", "Order item SKU is required");
        }
        if (productName == null || productName.isBlank()) {
            throw new BusinessException("INVALID_ORDER_ITEM_NAME", "Order item product name is required");
        }
        if (quantity <= 0) {
            throw new BusinessException("INVALID_ORDER_ITEM_QUANTITY", "Order item quantity must be greater than zero");
        }
        if (unitPrice == null || unitPrice.signum() < 0) {
            throw new BusinessException("INVALID_ORDER_ITEM_PRICE", "Order item unit price must be zero or greater");
        }
        BigDecimal expectedTotal = unitPrice.multiply(BigDecimal.valueOf(quantity));
        if (totalPrice == null || totalPrice.compareTo(expectedTotal) != 0) {
            throw new BusinessException("INVALID_ORDER_ITEM_TOTAL", "Order item total price must equal unit price times quantity");
        }

        this.id = id;
        this.productId = productId;
        this.sku = sku.trim();
        this.productName = productName.trim();
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.totalPrice = totalPrice;
        this.createdAt = createdAt;
    }

    public UUID id() {
        return id;
    }

    public UUID productId() {
        return productId;
    }

    public String sku() {
        return sku;
    }

    public String productName() {
        return productName;
    }

    public int quantity() {
        return quantity;
    }

    public BigDecimal unitPrice() {
        return unitPrice;
    }

    public BigDecimal totalPrice() {
        return totalPrice;
    }

    public OffsetDateTime createdAt() {
        return createdAt;
    }
}
