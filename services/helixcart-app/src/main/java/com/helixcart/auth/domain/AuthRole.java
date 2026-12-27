package com.helixcart.auth.domain;

/**
 * Application roles recognized by HelixCart.
 *
 * <p>Roles are mapped from JWT claims into Spring Security authorities with
 * the {@code ROLE_} prefix. Keeping the role names centralized avoids stringly
 * typed authorization rules across controllers and services.
 */
public enum AuthRole {
    ADMIN,
    CUSTOMER
}
