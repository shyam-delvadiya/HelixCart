package com.helixcart.order.application;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Catalog-resolved order line item ready for persistence.
 */
public record ResolvedOrderItem(
        UUID productId,
        String sku,
        String productName,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal totalPrice
) {
}
