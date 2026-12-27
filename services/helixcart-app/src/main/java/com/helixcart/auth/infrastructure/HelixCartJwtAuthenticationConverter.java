package com.helixcart.auth.infrastructure;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Converts a validated JWT into a Spring Security authentication token.
 *
 * <p>The converter keeps default OAuth2 scope authorities and adds HelixCart
 * role authorities from the configured roles claim. It supports both common
 * role formats:
 * - a collection of role strings, e.g. {@code ["ADMIN", "CUSTOMER"]}
 * - a map of role names to metadata, which matches Zitadel project roles
 *
 * <p>All application roles are normalized to {@code ROLE_<ROLE>} so standard
 * Spring Security expressions such as {@code hasRole("ADMIN")} work.
 */
public class HelixCartJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final JwtGrantedAuthoritiesConverter scopeAuthoritiesConverter = new JwtGrantedAuthoritiesConverter();
    private final AuthProperties authProperties;

    public HelixCartJwtAuthenticationConverter(AuthProperties authProperties) {
        this.authProperties = authProperties;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new LinkedHashSet<>(scopeAuthoritiesConverter.convert(jwt));
        authorities.addAll(extractRoleAuthorities(jwt));

        String principalName = jwt.getClaimAsString(authProperties.getPrincipalClaim());
        if (principalName == null || principalName.isBlank()) {
            principalName = jwt.getSubject();
        }

        return new JwtAuthenticationToken(jwt, authorities, principalName);
    }

    private Collection<GrantedAuthority> extractRoleAuthorities(Jwt jwt) {
        Object rolesClaim = jwt.getClaims().get(authProperties.getRolesClaim());
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();

        if (rolesClaim instanceof Collection<?> roles) {
            roles.stream()
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .filter(role -> !role.isBlank())
                    .map(this::toRoleAuthority)
                    .forEach(authorities::add);
        }

        if (rolesClaim instanceof Map<?, ?> roles) {
            roles.keySet().stream()
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .filter(role -> !role.isBlank())
                    .map(this::toRoleAuthority)
                    .forEach(authorities::add);
        }

        return authorities;
    }

    private GrantedAuthority toRoleAuthority(String role) {
        String normalizedRole = role.trim().toUpperCase();
        if (normalizedRole.startsWith("ROLE_")) {
            return new SimpleGrantedAuthority(normalizedRole);
        }
        return new SimpleGrantedAuthority("ROLE_" + normalizedRole);
    }
}
