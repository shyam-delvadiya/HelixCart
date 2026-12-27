package com.helixcart.order.domain;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Lifecycle states and allowed transitions for an order.
 *
 * <p>Keeping transition rules on the enum ensures every layer evaluates the
 * same state machine without duplicating conditionals.
 */
public enum OrderStatus {
    PENDING,
    CONFIRMED,
    SHIPPED,
    DELIVERED,
    CANCELLED;

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS = new EnumMap<>(OrderStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(PENDING, Set.of(CONFIRMED, CANCELLED));
        ALLOWED_TRANSITIONS.put(CONFIRMED, Set.of(SHIPPED, CANCELLED));
        ALLOWED_TRANSITIONS.put(SHIPPED, Set.of(DELIVERED));
        ALLOWED_TRANSITIONS.put(DELIVERED, Set.of());
        ALLOWED_TRANSITIONS.put(CANCELLED, Set.of());
    }

    public boolean canTransitionTo(OrderStatus target) {
        if (target == null) {
            return false;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(this, Set.of()).contains(target);
    }
}
