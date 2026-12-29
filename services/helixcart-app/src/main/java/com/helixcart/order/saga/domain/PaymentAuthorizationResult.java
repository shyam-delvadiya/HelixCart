package com.helixcart.order.saga.domain;

/**
 * Result of attempting to authorize payment for an order during the saga.
 */
public record PaymentAuthorizationResult(
        boolean authorized,
        String paymentReference,
        String failureReason) {

    public static PaymentAuthorizationResult approve(String paymentReference) {
        return new PaymentAuthorizationResult(true, paymentReference, null);
    }

    public static PaymentAuthorizationResult decline(String failureReason) {
        return new PaymentAuthorizationResult(false, null, failureReason);
    }
}
