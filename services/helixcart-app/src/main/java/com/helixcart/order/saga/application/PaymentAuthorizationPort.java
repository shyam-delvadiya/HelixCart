package com.helixcart.order.saga.application;

import com.helixcart.order.saga.domain.PaymentAuthorizationResult;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Port for authorizing payment during the Order Saga.
 *
 * <p>In Phase 4 this is backed by a local simulation adapter; in Phase 5 it swaps
 * cleanly for an external Payment service client without changing saga orchestration.
 */
public interface PaymentAuthorizationPort {

    PaymentAuthorizationResult authorize(UUID orderId, UUID customerId, BigDecimal amount, String currency);
}
