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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderCatalogServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductCatalog productCatalog;

    @Mock
    private InventoryCatalog inventoryCatalog;

    @Mock
    private OutboxEventWriter outboxEventWriter;

    private OrderCatalogService service;

    @BeforeEach
    void setUp() {
        service = new OrderCatalogService(orderRepository, productCatalog, inventoryCatalog, outboxEventWriter);
    }

    @Test
    void create_withValidItems_mergesDuplicatesReservesStockAndSnapshotsPrice() {
        UUID customerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Product product = product(productId, "SKU-001", "Widget", new BigDecimal("25.50"), ProductStatus.ACTIVE);

        when(productCatalog.get(productId)).thenReturn(product);
        when(orderRepository.save(any(NewOrder.class))).thenAnswer(invocation -> toOrder(invocation.getArgument(0)));

        CreateOrderCommand command = new CreateOrderCommand(
                customerId,
                "eur",
                "Leave at door",
                List.of(
                        new OrderItemCommand(productId, 2),
                        new OrderItemCommand(productId, 1)));

        Order created = service.create(command);

        verify(inventoryCatalog).reserve(productId, 3);

        ArgumentCaptor<NewOrder> captor = ArgumentCaptor.forClass(NewOrder.class);
        verify(orderRepository).save(captor.capture());
        NewOrder saved = captor.getValue();

        assertThat(saved.orderNumber()).startsWith("ORD-");
        assertThat(saved.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(saved.currency()).isEqualTo("EUR");
        assertThat(saved.totalAmount()).isEqualByComparingTo("76.50");
        assertThat(saved.items()).hasSize(1);
        assertThat(saved.items().get(0).quantity()).isEqualTo(3);
        assertThat(saved.items().get(0).sku()).isEqualTo("SKU-001");
        assertThat(created.totalAmount()).isEqualByComparingTo("76.50");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(outboxEventWriter).recordEvent(
                eq("order"),
                eq(created.id()),
                eq("order.created.v1"),
                eq("order"),
                payloadCaptor.capture());
        assertThat(payloadCaptor.getValue()).containsEntry("status", "PENDING");
        assertThat(payloadCaptor.getValue()).containsEntry("currency", "EUR");
    }

    @Test
    void create_withInactiveProduct_throwsProductNotAvailable() {
        UUID productId = UUID.randomUUID();
        Product inactiveProduct = product(productId, "SKU-002", "Archived Item", BigDecimal.TEN, ProductStatus.INACTIVE);
        when(productCatalog.get(productId)).thenReturn(inactiveProduct);

        CreateOrderCommand command = new CreateOrderCommand(
                UUID.randomUUID(),
                "USD",
                null,
                List.of(new OrderItemCommand(productId, 1)));

        assertThatThrownBy(() -> service.create(command))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("not active");

        verify(inventoryCatalog, never()).reserve(any(), anyInt());
        verify(orderRepository, never()).save(any());
        verify(outboxEventWriter, never()).recordEvent(any(), any(), any(), any(), any());
    }

    @Test
    void create_withEmptyItems_throwsBusinessException() {
        CreateOrderCommand command = new CreateOrderCommand(UUID.randomUUID(), "USD", null, List.of());

        assertThatThrownBy(() -> service.create(command))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("at least one item");
    }

    @Test
    void create_withInvalidCurrency_throwsBusinessException() {
        CreateOrderCommand command = new CreateOrderCommand(
                UUID.randomUUID(),
                "US1",
                null,
                List.of(new OrderItemCommand(UUID.randomUUID(), 1)));

        assertThatThrownBy(() -> service.create(command))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("3-letter ISO code");
    }

    @Test
    void transitionStatus_fromPendingToCancelled_releasesReservedInventory() {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Order existing = existingOrder(orderId, productId, 2, OrderStatus.PENDING);
        Order cancelled = existingOrder(orderId, productId, 2, OrderStatus.CANCELLED);

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(existing));
        when(orderRepository.updateStatus(orderId, OrderStatus.CANCELLED)).thenReturn(cancelled);

        Order result = service.transitionStatus(orderId, OrderStatus.CANCELLED);

        assertThat(result.status()).isEqualTo(OrderStatus.CANCELLED);
        verify(inventoryCatalog).release(productId, 2);
        verify(inventoryCatalog, never()).deductReserved(any(), anyInt());
        verify(orderRepository).updateStatus(orderId, OrderStatus.CANCELLED);
        verify(outboxEventWriter).recordEvent(
                eq("order"),
                eq(orderId),
                eq("order.cancelled.v1"),
                eq("order"),
                any());
    }

    @Test
    void transitionStatus_fromPendingToConfirmed_doesNotReleaseInventory() {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Order existing = existingOrder(orderId, productId, 2, OrderStatus.PENDING);
        Order confirmed = existingOrder(orderId, productId, 2, OrderStatus.CONFIRMED);

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(existing));
        when(orderRepository.updateStatus(orderId, OrderStatus.CONFIRMED)).thenReturn(confirmed);

        Order result = service.transitionStatus(orderId, OrderStatus.CONFIRMED);

        assertThat(result.status()).isEqualTo(OrderStatus.CONFIRMED);
        verify(inventoryCatalog, never()).release(any(), anyInt());
        verify(inventoryCatalog, never()).deductReserved(any(), anyInt());
        verify(outboxEventWriter).recordEvent(
                eq("order"),
                eq(orderId),
                eq("order.confirmed.v1"),
                eq("order"),
                any());
    }

    @Test
    void transitionStatus_fromConfirmedToShipped_deductsReservedInventoryAndRecordsEvent() {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Order existing = existingOrder(orderId, productId, 2, OrderStatus.CONFIRMED);
        Order shipped = existingOrder(orderId, productId, 2, OrderStatus.SHIPPED);

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(existing));
        when(orderRepository.updateStatus(orderId, OrderStatus.SHIPPED)).thenReturn(shipped);

        Order result = service.transitionStatus(orderId, OrderStatus.SHIPPED);

        assertThat(result.status()).isEqualTo(OrderStatus.SHIPPED);
        verify(inventoryCatalog).deductReserved(productId, 2);
        verify(inventoryCatalog, never()).release(any(), anyInt());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(outboxEventWriter).recordEvent(
                eq("order"),
                eq(orderId),
                eq("order.shipped.v1"),
                eq("order"),
                payloadCaptor.capture());
        assertThat(payloadCaptor.getValue()).containsEntry("previousStatus", "CONFIRMED");
        assertThat(payloadCaptor.getValue()).containsEntry("status", "SHIPPED");
    }

    @Test
    void transitionStatus_withInvalidTransition_throwsBusinessException() {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Order existing = existingOrder(orderId, productId, 2, OrderStatus.PENDING);

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.transitionStatus(orderId, OrderStatus.DELIVERED))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Cannot transition order from PENDING to DELIVERED");

        verify(orderRepository, never()).updateStatus(any(), any());
        verify(outboxEventWriter, never()).recordEvent(any(), any(), any(), any(), any());
    }

    @Test
    void get_whenMissing_throwsResourceNotFound() {
        UUID orderId = UUID.randomUUID();
        when(orderRepository.findById(orderId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(orderId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private Product product(UUID id, String sku, String name, BigDecimal price, ProductStatus status) {
        OffsetDateTime now = OffsetDateTime.now();
        return new Product(id, sku, name, "desc", price, status, Set.of(), now, now);
    }

    private Order existingOrder(UUID orderId, UUID productId, int quantity, OrderStatus status) {
        OffsetDateTime now = OffsetDateTime.now();
        OrderItem item = new OrderItem(
                UUID.randomUUID(),
                productId,
                "SKU-001",
                "Widget",
                quantity,
                BigDecimal.TEN,
                BigDecimal.TEN.multiply(BigDecimal.valueOf(quantity)),
                now);
        return new Order(
                orderId,
                "ORD-20261227-12345678",
                UUID.randomUUID(),
                status,
                item.totalPrice(),
                "USD",
                null,
                List.of(item),
                now,
                now);
    }

    private Order toOrder(NewOrder newOrder) {
        OffsetDateTime now = OffsetDateTime.now();
        List<OrderItem> items = newOrder.items().stream()
                .map(item -> new OrderItem(
                        UUID.randomUUID(),
                        item.productId(),
                        item.sku(),
                        item.productName(),
                        item.quantity(),
                        item.unitPrice(),
                        item.totalPrice(),
                        now))
                .toList();
        return new Order(
                UUID.randomUUID(),
                newOrder.orderNumber(),
                newOrder.customerId(),
                newOrder.status(),
                newOrder.totalAmount(),
                newOrder.currency(),
                newOrder.notes(),
                items,
                now,
                now);
    }
}
