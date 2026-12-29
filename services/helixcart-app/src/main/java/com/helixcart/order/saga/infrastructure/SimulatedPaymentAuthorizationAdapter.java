package com.helixcart.order.saga.infrastructure;

import com.helixcart.order.saga.application.PaymentAuthorizationPort;
import com.helixcart.order.saga.domain.PaymentAuthorizationResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Phase 4 simulation adapter for {@link PaymentAuthorizationPort}.
 *
 * <p>Approves positive amounts up to {@code helixcart.events.kafka.payment-max-amount}
 * and declines invalid or over-limit orders so both confirmation and compensating
 * inventory-release paths can be exercised end-to-end without external payment credentials.
 */
@Component
class SimulatedPaymentAuthorizationAdapter implements PaymentAuthorizationPort {

    private final BigDecimal maxAutoApproveAmount;

    SimulatedPaymentAuthorizationAdapter(
            @Value("${helixcart.events.kafka.payment-max-amount:10000.00}") BigDecimal maxAutoApproveAmount) {
        this.maxAutoApproveAmount = maxAutoApproveAmount;
    }

    @Override
    public PaymentAuthorizationResult authorize(UUID orderId, UUID customerId, BigDecimal amount, String currency) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return PaymentAuthorizationResult.decline("Payment amount must be greater than zero");
        }
        if (amount.compareTo(maxAutoApproveAmount) > 0) {
            return PaymentAuthorizationResult.decline("Payment amount exceeds auto-authorization limit");
        }
        String reference = "PAY-" + orderId.toString().substring(0, 8).toUpperCase();
        return PaymentAuthorizationResult.approve(reference);
    }
}
