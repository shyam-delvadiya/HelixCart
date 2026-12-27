package com.helixcart.common.events.domain;

/**
 * Delivery lifecycle states for transactional outbox records.
 */
public enum OutboxStatus {
    PENDING,
    PUBLISHED,
    FAILED
}
