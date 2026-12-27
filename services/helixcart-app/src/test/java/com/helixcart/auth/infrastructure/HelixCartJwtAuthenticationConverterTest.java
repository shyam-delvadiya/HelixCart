package com.helixcart.auth.infrastructure;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class HelixCartJwtAuthenticationConverterTest {

    private final AuthProperties authProperties = new AuthProperties();
    private final HelixCartJwtAuthenticationConverter converter =
            new HelixCartJwtAuthenticationConverter(authProperties);

    @Test
    void convert_withZitadelRoleMap_addsRoleAuthorities() {
        Jwt jwt = jwt(Map.of(
                "sub", "user-123",
                "urn:zitadel:iam:org:project:roles", Map.of(
                        "admin", Map.of("projectId", "project-1"),
                        "customer", Map.of("projectId", "project-1"))));

        AbstractAuthenticationToken authentication = converter.convert(jwt);

        assertThat(authentication.getName()).isEqualTo("user-123");
        assertThat(authentication.getAuthorities())
                .extracting("authority")
                .contains("ROLE_ADMIN", "ROLE_CUSTOMER");
    }

    @Test
    void convert_withProjectScopedZitadelRoleClaim_addsRoleAuthorities() {
        String scopedClaim = "urn:zitadel:iam:org:project:123456789:roles";
        authProperties.setRolesClaim(scopedClaim);
        Jwt jwt = jwt(Map.of(
                "sub", "user-123",
                scopedClaim, Map.of("ADMIN", Map.of("orgId", "org-1"))));

        AbstractAuthenticationToken authentication = converter.convert(jwt);

        assertThat(authentication.getAuthorities())
                .extracting("authority")
                .contains("ROLE_ADMIN");
    }

    @Test
    void convert_withRoleCollection_addsRoleAuthorities() {
        authProperties.setRolesClaim("roles");
        Jwt jwt = jwt(Map.of("sub", "user-123", "roles", List.of("ADMIN", "customer", "  ")));

        AbstractAuthenticationToken authentication = converter.convert(jwt);

        assertThat(authentication.getAuthorities())
                .extracting("authority")
                .contains("ROLE_ADMIN", "ROLE_CUSTOMER")
                .doesNotContain("ROLE_");
    }

    @Test
    void convert_withScopes_keepsScopeAuthorities() {
        Jwt jwt = jwt(Map.of("sub", "user-123", "scope", "catalog:read inventory:read"));

        AbstractAuthenticationToken authentication = converter.convert(jwt);

        assertThat(authentication.getAuthorities())
                .extracting("authority")
                .contains("SCOPE_catalog:read", "SCOPE_inventory:read");
    }

    private Jwt jwt(Map<String, Object> claims) {
        return new Jwt(
                "token",
                Instant.now(),
                Instant.now().plusSeconds(300),
                Map.of("alg", "none"),
                claims);
    }
}
