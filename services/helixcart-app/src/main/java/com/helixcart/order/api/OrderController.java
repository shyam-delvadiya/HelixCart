package com.helixcart.order.api;

import com.helixcart.common.api.ApiResponse;
import com.helixcart.common.exception.ResourceNotFoundException;
import com.helixcart.order.application.OrderCatalog;
import com.helixcart.order.domain.OrderStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

/**
 * REST API for order lifecycle operations.
 *
 * <p>The controller stays thin and delegates pricing, inventory reservation,
 * and state-transition enforcement to {@link OrderCatalog}.
 *
 * <p>Note: customer ownership checks tying {@code customerId} to the JWT
 * {@code sub} claim will be tightened once customer identity records are added.
 */
@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "Orders", description = "Order placement and lifecycle management")
class OrderController {

    private static final int MAX_PAGE_SIZE = 100;

    private final OrderCatalog orderCatalog;

    OrderController(OrderCatalog orderCatalog) {
        this.orderCatalog = orderCatalog;
    }

    @PostMapping
    @Operation(summary = "Create an order and reserve inventory")
    ResponseEntity<ApiResponse<OrderResponse>> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        OrderResponse response = OrderMapper.toResponse(orderCatalog.create(OrderMapper.toCommand(request)));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();

        return ResponseEntity.created(location).body(ApiResponse.ok(response));
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "Get an order by id")
    ApiResponse<OrderResponse> getOrder(@PathVariable UUID orderId) {
        return ApiResponse.ok(OrderMapper.toResponse(orderCatalog.get(orderId)));
    }

    @GetMapping("/number/{orderNumber}")
    @Operation(summary = "Get an order by order number")
    ApiResponse<OrderResponse> getOrderByNumber(@PathVariable String orderNumber) {
        return orderCatalog.findByOrderNumber(orderNumber)
                .map(OrderMapper::toResponse)
                .map(ApiResponse::ok)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderNumber));
    }

    @GetMapping
    @Operation(summary = "Search orders by customer or status")
    ApiResponse<OrderPageResponse<OrderResponse>> searchOrders(
            @Parameter(description = "Optional customer ID filter")
            @RequestParam(required = false) UUID customerId,
            @Parameter(description = "Optional order status filter")
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by("createdAt").descending());

        return ApiResponse.ok(OrderPageResponse.from(orderCatalog.search(customerId, status, pageable)
                .map(OrderMapper::toResponse)));
    }

    @PatchMapping("/{orderId}/status")
    @Operation(summary = "Transition an order status")
    ApiResponse<OrderResponse> updateOrderStatus(
            @PathVariable UUID orderId,
            @Valid @RequestBody OrderStatusRequest request) {
        return ApiResponse.ok(OrderMapper.toResponse(
                orderCatalog.transitionStatus(orderId, request.status())));
    }
}
