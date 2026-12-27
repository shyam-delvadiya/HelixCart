package com.helixcart.order.application;

import com.helixcart.catalog.application.ProductCatalog;
import com.helixcart.catalog.domain.Product;
import com.helixcart.catalog.domain.ProductStatus;
import com.helixcart.common.events.application.OutboxEventWriter;
import com.helixcart.common.exception.BusinessException;
import com.helixcart.common.exception.ResourceNotFoundException;
import com.helixcart.inventory.application.InventoryCatalog;
import com.helixcart.order.domain.Order;
import com.helixcart.order.domain.OrderItem;
import com.helixcart.order.domain.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Order application service.
 *
 * <p>Coordinates order placement and status transitions while preserving
 * module boundaries:
 * - Product details and pricing are read through {@link ProductCatalog}.
 * - Stock reservations, cancellation releases, and shipment deductions go through {@link InventoryCatalog}.
 * - Duplicate product lines are merged before reserving stock.
 * - Cancelling an order releases all reserved item quantities.
 * - Shipping an order deducts all reserved item quantities from stock on hand.
 * - Lifecycle domain events are persisted atomically via {@link OutboxEventWriter}.
 */
@Service
public class OrderCatalogService implements OrderCatalog {

    private static final DateTimeFormatter ORDER_DATE_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;
    private static final String AGGREGATE_TYPE = "order";
    private static final String PRODUCER = "order";

    private final OrderRepository orderRepository;
    private final ProductCatalog productCatalog;
    private final InventoryCatalog inventoryCatalog;
    private final OutboxEventWriter outboxEventWriter;

    public OrderCatalogService(
            OrderRepository orderRepository,
            ProductCatalog productCatalog,
            InventoryCatalog inventoryCatalog,
            OutboxEventWriter outboxEventWriter) {
        this.orderRepository = orderRepository;
        this.productCatalog = productCatalog;
        this.inventoryCatalog = inventoryCatalog;
        this.outboxEventWriter = outboxEventWriter;
    }

    @Override
    @Transactional
    public Order create(CreateOrderCommand command) {
        if (command == null || command.customerId() == null) {
            throw new BusinessException("INVALID_ORDER_CUSTOMER", "Customer id is required");
        }
        if (command.items() == null || command.items().isEmpty()) {
            throw new BusinessException("EMPTY_ORDER_ITEMS", "Order must contain at least one item");
        }

        String currency = normalizeCurrency(command.currency());
        Map<UUID, Integer> quantitiesByProduct = aggregateItemQuantities(command.items());

        List<ResolvedOrderItem> resolvedItems = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;

        for (Map.Entry<UUID, Integer> entry : quantitiesByProduct.entrySet()) {
            UUID productId = entry.getKey();
            int quantity = entry.getValue();

            Product product = productCatalog.get(productId);
            if (product.status() != ProductStatus.ACTIVE) {
                throw new BusinessException(
                        "PRODUCT_NOT_AVAILABLE",
                        "Product is not active and cannot be ordered: " + product.sku());
            }

            inventoryCatalog.reserve(productId, quantity);

            BigDecimal lineTotal = product.price().multiply(BigDecimal.valueOf(quantity));
            totalAmount = totalAmount.add(lineTotal);
            resolvedItems.add(new ResolvedOrderItem(
                    product.id(),
                    product.sku(),
                    product.name(),
                    quantity,
                    product.price(),
                    lineTotal));
        }

        NewOrder newOrder = new NewOrder(
                generateOrderNumber(),
                command.customerId(),
                OrderStatus.PENDING,
                totalAmount,
                currency,
                command.notes(),
                resolvedItems);

        Order saved = orderRepository.save(newOrder);
        outboxEventWriter.recordEvent(
                AGGREGATE_TYPE,
                saved.id(),
                "order.created.v1",
                PRODUCER,
                buildOrderPayload(saved, null));
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public Order get(UUID orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId.toString()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Order> findByOrderNumber(String orderNumber) {
        return orderRepository.findByOrderNumber(orderNumber);
    }

    @Override
    @Transactional
    public Order transitionStatus(UUID orderId, OrderStatus targetStatus) {
        if (targetStatus == null) {
            throw new BusinessException("INVALID_ORDER_STATUS", "Target order status is required");
        }

        Order existing = get(orderId);
        if (!existing.status().canTransitionTo(targetStatus)) {
            throw new BusinessException(
                    "INVALID_ORDER_TRANSITION",
                    "Cannot transition order from " + existing.status() + " to " + targetStatus);
        }

        if (targetStatus == OrderStatus.CANCELLED) {
            for (OrderItem item : existing.items()) {
                inventoryCatalog.release(item.productId(), item.quantity());
            }
        } else if (targetStatus == OrderStatus.SHIPPED) {
            for (OrderItem item : existing.items()) {
                inventoryCatalog.deductReserved(item.productId(), item.quantity());
            }
        }

        Order updated = orderRepository.updateStatus(orderId, targetStatus);
        outboxEventWriter.recordEvent(
                AGGREGATE_TYPE,
                updated.id(),
                eventTypeFor(targetStatus),
                PRODUCER,
                buildOrderPayload(updated, existing.status()));
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Order> search(UUID customerId, OrderStatus status, Pageable pageable) {
        return orderRepository.search(customerId, status, pageable);
    }

    private Map<UUID, Integer> aggregateItemQuantities(List<OrderItemCommand> items) {
        Map<UUID, Integer> merged = new LinkedHashMap<>();
        for (OrderItemCommand item : items) {
            if (item == null || item.productId() == null) {
                throw new BusinessException("INVALID_ORDER_ITEM_PRODUCT", "Order item product id is required");
            }
            if (item.quantity() <= 0) {
                throw new BusinessException("INVALID_ORDER_ITEM_QUANTITY", "Order item quantity must be greater than zero");
            }
            merged.merge(item.productId(), item.quantity(), Math::addExact);
        }
        return merged;
    }

    private String normalizeCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return "USD";
        }
        String normalized = currency.trim().toUpperCase();
        if (normalized.length() != 3 || !normalized.chars().allMatch(Character::isLetter)) {
            throw new BusinessException("INVALID_ORDER_CURRENCY", "Currency must be a 3-letter ISO code");
        }
        return normalized;
    }

    private String generateOrderNumber() {
        String datePart = LocalDate.now(ZoneOffset.UTC).format(ORDER_DATE_FORMAT);
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        return "ORD-" + datePart + "-" + randomPart;
    }

    private String eventTypeFor(OrderStatus status) {
        return "order." + status.name().toLowerCase(Locale.ROOT) + ".v1";
    }

    private Map<String, Object> buildOrderPayload(Order order, OrderStatus previousStatus) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", order.id());
        payload.put("orderNumber", order.orderNumber());
        payload.put("customerId", order.customerId());
        payload.put("status", order.status().name());
        if (previousStatus != null) {
            payload.put("previousStatus", previousStatus.name());
        }
        payload.put("totalAmount", order.totalAmount());
        payload.put("currency", order.currency());

        List<Map<String, Object>> items = new ArrayList<>();
        for (OrderItem item : order.items()) {
            Map<String, Object> itemMap = new LinkedHashMap<>();
            itemMap.put("productId", item.productId());
            itemMap.put("sku", item.sku());
            itemMap.put("productName", item.productName());
            itemMap.put("quantity", item.quantity());
            itemMap.put("unitPrice", item.unitPrice());
            itemMap.put("totalPrice", item.totalPrice());
            items.add(itemMap);
        }
        payload.put("items", items);
        return payload;
    }
}
