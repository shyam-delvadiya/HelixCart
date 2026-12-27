package com.helixcart.order.api;

import com.helixcart.common.exception.GlobalExceptionHandler;
import com.helixcart.config.SecurityConfig;
import com.helixcart.order.application.CreateOrderCommand;
import com.helixcart.order.application.OrderCatalog;
import com.helixcart.order.domain.Order;
import com.helixcart.order.domain.OrderItem;
import com.helixcart.order.domain.OrderStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web slice test exercising the real Spring Security filter chain,
 * {@code HelixCartJwtAuthenticationConverter} (Zitadel role map),
 * {@code OrderController}, and {@code GlobalExceptionHandler}.
 */
@WebMvcTest(controllers = OrderController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = {
        "helixcart.auth.jwt.enabled=true",
        "helixcart.auth.jwt.issuer-uri=http://localhost:8081"
})
class OrderApiSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderCatalog orderCatalog;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void getOrders_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/orders"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createOrder_asCustomer_returns201() throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Order created = sampleOrder(UUID.randomUUID(), customerId, productId, OrderStatus.PENDING);

        when(jwtDecoder.decode("customer-token")).thenReturn(zitadelJwt("cust-1", "customer"));
        when(orderCatalog.create(any(CreateOrderCommand.class))).thenReturn(created);

        String body = """
                {
                  "customerId": "%s",
                  "currency": "USD",
                  "items": [{"productId": "%s", "quantity": 2}]
                }
                """.formatted(customerId, productId);

        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer customer-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.items[0].quantity").value(2));
    }

    @Test
    void updateOrderStatus_asCustomer_returns403() throws Exception {
        UUID orderId = UUID.randomUUID();
        when(jwtDecoder.decode("customer-token")).thenReturn(zitadelJwt("cust-1", "customer"));

        mockMvc.perform(patch("/api/v1/orders/{orderId}/status", orderId)
                        .header("Authorization", "Bearer customer-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "CONFIRMED"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateOrderStatus_asAdmin_returns200() throws Exception {
        UUID orderId = UUID.randomUUID();
        Order confirmed = sampleOrder(orderId, UUID.randomUUID(), UUID.randomUUID(), OrderStatus.CONFIRMED);

        when(jwtDecoder.decode("admin-token")).thenReturn(zitadelJwt("admin-1", "admin"));
        when(orderCatalog.transitionStatus(eq(orderId), eq(OrderStatus.CONFIRMED))).thenReturn(confirmed);

        mockMvc.perform(patch("/api/v1/orders/{orderId}/status", orderId)
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "CONFIRMED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }

    @Test
    void getOrder_withMalformedUuid_returns400() throws Exception {
        when(jwtDecoder.decode("customer-token")).thenReturn(zitadelJwt("cust-1", "customer"));

        mockMvc.perform(get("/api/v1/orders/not-a-uuid")
                        .header("Authorization", "Bearer customer-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_PARAMETER"));
    }

    @Test
    void updateOrderStatus_onOptimisticLockConflict_returns409() throws Exception {
        UUID orderId = UUID.randomUUID();
        when(jwtDecoder.decode("admin-token")).thenReturn(zitadelJwt("admin-1", "admin"));
        when(orderCatalog.transitionStatus(eq(orderId), eq(OrderStatus.CONFIRMED)))
                .thenThrow(new OptimisticLockingFailureException("Row was updated or deleted by another transaction"));

        mockMvc.perform(patch("/api/v1/orders/{orderId}/status", orderId)
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "CONFIRMED"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("CONCURRENT_MODIFICATION"));
    }

    private Jwt zitadelJwt(String subject, String role) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .issuedAt(now.minusSeconds(10))
                .expiresAt(now.plusSeconds(300))
                .subject(subject)
                .claim("urn:zitadel:iam:org:project:roles", Map.of(role, Map.of("orgId", "org-1")))
                .build();
    }

    private Order sampleOrder(UUID orderId, UUID customerId, UUID productId, OrderStatus status) {
        OffsetDateTime now = OffsetDateTime.now();
        OrderItem item = new OrderItem(
                UUID.randomUUID(),
                productId,
                "SKU-001",
                "Keyboard",
                2,
                new BigDecimal("50.00"),
                new BigDecimal("100.00"),
                now);
        return new Order(
                orderId,
                "ORD-20261227-12345678",
                customerId,
                status,
                new BigDecimal("100.00"),
                "USD",
                null,
                List.of(item),
                now,
                now);
    }
}
