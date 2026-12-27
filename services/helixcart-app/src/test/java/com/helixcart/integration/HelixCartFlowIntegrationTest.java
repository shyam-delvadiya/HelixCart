package com.helixcart.integration;

import com.helixcart.catalog.application.CategoryCatalog;
import com.helixcart.catalog.application.CategoryCommand;
import com.helixcart.catalog.application.ProductCatalog;
import com.helixcart.catalog.application.ProductCommand;
import com.helixcart.catalog.domain.Category;
import com.helixcart.catalog.domain.Product;
import com.helixcart.catalog.domain.ProductStatus;
import com.helixcart.common.events.application.IdempotencyGuard;
import com.helixcart.common.events.application.OutboxEventRepository;
import com.helixcart.common.events.domain.OutboxEvent;
import com.helixcart.common.events.domain.OutboxStatus;
import com.helixcart.common.exception.BusinessException;
import com.helixcart.inventory.application.InventoryCatalog;
import com.helixcart.inventory.application.InventoryCommand;
import com.helixcart.inventory.domain.InventoryItem;
import com.helixcart.order.application.CreateOrderCommand;
import com.helixcart.order.application.OrderCatalog;
import com.helixcart.order.application.OrderItemCommand;
import com.helixcart.order.domain.Order;
import com.helixcart.order.domain.OrderStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * End-to-end backend flow integration test backed by Testcontainers PostgreSQL
 * and Redis with full Flyway migrations (V1 + V2 + V3).
 */
@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
class HelixCartFlowIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgres:16-alpine"))
            .withDatabaseName("helixcart_test")
            .withUsername("helixcart")
            .withPassword("helixcart");

    @Container
    @SuppressWarnings("resource")
    static GenericContainer<?> redis = new GenericContainer<>(
            DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired
    private CategoryCatalog categoryCatalog;

    @Autowired
    private ProductCatalog productCatalog;

    @Autowired
    private InventoryCatalog inventoryCatalog;

    @Autowired
    private OrderCatalog orderCatalog;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private IdempotencyGuard idempotencyGuard;

    @Test
    void fullCommerceFlow_persistsReservesSearchesAndReleasesStock() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Category category = categoryCatalog.create(new CategoryCommand(
                "Keyboards-" + suffix,
                "keyboards-" + suffix,
                "Mechanical keyboards",
                null));

        assertThatThrownBy(() -> categoryCatalog.create(new CategoryCommand(
                "Keyboards-" + suffix,
                "keyboards-alt-" + suffix,
                "Duplicate name",
                null)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Category name already exists");

        Product product = productCatalog.create(new ProductCommand(
                "KB-" + suffix,
                "Helix Mechanical " + suffix,
                "Tactile keyboard",
                new BigDecimal("129.99"),
                ProductStatus.ACTIVE,
                Set.of(category.id())));

        Page<Product> searchPage = productCatalog.search(
                "Helix Mechanical " + suffix,
                ProductStatus.ACTIVE,
                PageRequest.of(0, 10, Sort.by("createdAt").descending()));

        assertThat(searchPage.getContent()).hasSize(1);
        assertThat(searchPage.getContent().get(0).categories())
                .extracting("id")
                .containsExactly(category.id());

        InventoryItem inventory = inventoryCatalog.create(new InventoryCommand(product.id(), 10, 2));
        assertThat(inventory.quantityAvailable()).isEqualTo(10);

        UUID customerId = UUID.randomUUID();
        Order order = orderCatalog.create(new CreateOrderCommand(
                customerId,
                "USD",
                "Integration test order",
                List.of(
                        new OrderItemCommand(product.id(), 2),
                        new OrderItemCommand(product.id(), 1))));

        assertThat(order.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(order.items()).hasSize(1);
        assertThat(order.items().get(0).quantity()).isEqualTo(3);
        assertThat(order.totalAmount()).isEqualByComparingTo("389.97");

        InventoryItem afterReserve = inventoryCatalog.getByProduct(product.id());
        assertThat(afterReserve.quantityReserved()).isEqualTo(3);
        assertThat(afterReserve.quantityAvailable()).isEqualTo(7);

        assertThatThrownBy(() -> inventoryCatalog.adjustStock(product.id(), 2))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Reserved quantity cannot exceed stock on hand");

        Page<Order> customerOrders = orderCatalog.search(
                customerId,
                OrderStatus.PENDING,
                PageRequest.of(0, 10, Sort.by("createdAt").descending()));
        assertThat(customerOrders.getContent()).hasSize(1);
        assertThat(customerOrders.getContent().get(0).items()).hasSize(1);

        Order cancelled = orderCatalog.transitionStatus(order.id(), OrderStatus.CANCELLED);
        assertThat(cancelled.status()).isEqualTo(OrderStatus.CANCELLED);

        InventoryItem afterRelease = inventoryCatalog.getByProduct(product.id());
        assertThat(afterRelease.quantityReserved()).isEqualTo(0);
        assertThat(afterRelease.quantityAvailable()).isEqualTo(10);

        List<OutboxEvent> cancelledOrderEvents = outboxEventRepository.findByAggregate("order", order.id());
        assertThat(cancelledOrderEvents)
                .extracting(OutboxEvent::eventType)
                .containsExactly("order.created.v1", "order.cancelled.v1");
        assertThat(cancelledOrderEvents)
                .allMatch(event -> event.status() == OutboxStatus.PENDING);

        Order shippedOrder = orderCatalog.create(new CreateOrderCommand(
                customerId,
                "USD",
                "Shipment deduction test",
                List.of(new OrderItemCommand(product.id(), 4))));
        orderCatalog.transitionStatus(shippedOrder.id(), OrderStatus.CONFIRMED);
        orderCatalog.transitionStatus(shippedOrder.id(), OrderStatus.SHIPPED);

        InventoryItem afterShipment = inventoryCatalog.getByProduct(product.id());
        assertThat(afterShipment.quantityOnHand()).isEqualTo(6);
        assertThat(afterShipment.quantityReserved()).isEqualTo(0);
        assertThat(afterShipment.quantityAvailable()).isEqualTo(6);

        List<OutboxEvent> shippedOrderEvents = outboxEventRepository.findByAggregate("order", shippedOrder.id());
        assertThat(shippedOrderEvents)
                .extracting(OutboxEvent::eventType)
                .containsExactly("order.created.v1", "order.confirmed.v1", "order.shipped.v1");

        UUID eventId = shippedOrderEvents.get(0).id();
        assertThat(idempotencyGuard.tryClaim(eventId, "fulfillment-group", "order.created.v1")).isTrue();
        assertThat(idempotencyGuard.tryClaim(eventId, "fulfillment-group", "order.created.v1")).isFalse();
        assertThat(idempotencyGuard.tryClaim(eventId, "notification-group", "order.created.v1")).isTrue();
    }
}
