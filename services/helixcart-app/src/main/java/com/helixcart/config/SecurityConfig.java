package com.helixcart.config;

import com.helixcart.auth.domain.AuthRole;
import com.helixcart.auth.infrastructure.AuthProperties;
import com.helixcart.auth.infrastructure.HelixCartJwtAuthenticationConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.StringUtils;

/**
 * Security Configuration
 *
 * <p>Phase 2 wires the application as an OAuth2 resource server when JWT
 * validation is explicitly enabled. This lets local development keep using the
 * lightweight security skeleton while deployed environments validate Zitadel
 * access tokens and enforce RBAC.
 *
 * <p>Current posture:
 * - Actuator health and metrics endpoints are public (required for Kubernetes probes and Prometheus).
 * - OpenAPI documentation is public (developer tooling).
 * - Catalog and inventory writes require the ADMIN role.
 * - Catalog and inventory reads require authentication.
 * - Stateless session — no server-side session state (JWT-based auth is stateless by design).
 * - CSRF disabled — appropriate for stateless REST APIs consumed by non-browser clients.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties(AuthProperties.class)
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AuthProperties authProperties,
            Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter) throws Exception {
        http
            // Stateless — no HTTP session, auth state carried in JWT
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

            // CSRF not needed for stateless REST APIs
            .csrf(AbstractHttpConfigurer::disable)

            .authorizeHttpRequests(auth -> auth
                // Infrastructure endpoints — must be public for Kubernetes probes and Prometheus
                .requestMatchers(
                    "/actuator/health",
                    "/actuator/health/**",
                    "/actuator/prometheus"
                ).permitAll()

                // API documentation — public for developer access
                .requestMatchers(
                    "/api-docs/**",
                    "/swagger-ui/**",
                    "/swagger-ui.html"
                ).permitAll()

                // Domain writes — restricted to operators/admins
                .requestMatchers(HttpMethod.POST, "/api/v1/products", "/api/v1/products/**").hasRole(AuthRole.ADMIN.name())
                .requestMatchers(HttpMethod.PUT, "/api/v1/products", "/api/v1/products/**").hasRole(AuthRole.ADMIN.name())
                .requestMatchers(HttpMethod.PATCH, "/api/v1/products", "/api/v1/products/**").hasRole(AuthRole.ADMIN.name())
                .requestMatchers(HttpMethod.POST, "/api/v1/categories", "/api/v1/categories/**").hasRole(AuthRole.ADMIN.name())
                .requestMatchers(HttpMethod.PUT, "/api/v1/categories", "/api/v1/categories/**").hasRole(AuthRole.ADMIN.name())
                .requestMatchers(HttpMethod.POST, "/api/v1/inventory", "/api/v1/inventory/**").hasRole(AuthRole.ADMIN.name())
                .requestMatchers(HttpMethod.PATCH, "/api/v1/inventory", "/api/v1/inventory/**").hasRole(AuthRole.ADMIN.name())
                .requestMatchers(HttpMethod.PATCH, "/api/v1/orders", "/api/v1/orders/**").hasRole(AuthRole.ADMIN.name())

                // Authenticated customers and admins may place orders
                .requestMatchers(HttpMethod.POST, "/api/v1/orders").authenticated()

                // Domain reads — any authenticated user may read catalog, inventory, and order state
                .requestMatchers(HttpMethod.GET, "/api/v1/**").authenticated()

                // All future endpoints require authentication unless explicitly opened above
                .anyRequest().authenticated()
            );

        if (authProperties.isEnabled()) {
            http.oauth2ResourceServer(oauth2 -> oauth2
                    .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)));
        }

        return http.build();
    }

    @Bean
    public Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter(AuthProperties authProperties) {
        return new HelixCartJwtAuthenticationConverter(authProperties);
    }

    @Bean
    @ConditionalOnProperty(prefix = "helixcart.auth.jwt", name = "enabled", havingValue = "true")
    public JwtDecoder jwtDecoder(AuthProperties authProperties) {
        JwtDecoder decoder;
        if (StringUtils.hasText(authProperties.getJwkSetUri())) {
            decoder = NimbusJwtDecoder.withJwkSetUri(authProperties.getJwkSetUri()).build();
        } else if (StringUtils.hasText(authProperties.getIssuerUri())) {
            decoder = JwtDecoders.fromIssuerLocation(authProperties.getIssuerUri());
        } else {
            throw new IllegalStateException(
                    "JWT authentication is enabled, but neither issuer-uri nor jwk-set-uri is configured");
        }

        if (decoder instanceof NimbusJwtDecoder nimbusJwtDecoder) {
            nimbusJwtDecoder.setJwtValidator(buildJwtValidator(authProperties));
        }

        return decoder;
    }

    /**
     * Builds the JWT validator chain. Always validates {@code iss} when an
     * issuer URI is configured — even when keys are loaded directly from
     * {@code jwk-set-uri} — and optionally validates {@code aud}.
     */
    static OAuth2TokenValidator<Jwt> buildJwtValidator(AuthProperties authProperties) {
        OAuth2TokenValidator<Jwt> defaultValidator = StringUtils.hasText(authProperties.getIssuerUri())
                ? JwtValidators.createDefaultWithIssuer(authProperties.getIssuerUri())
                : JwtValidators.createDefault();

        if (!StringUtils.hasText(authProperties.getAudience())) {
            return defaultValidator;
        }

        String expectedAudience = authProperties.getAudience().trim();
        OAuth2TokenValidator<Jwt> audienceValidator = jwt ->
                jwt.getAudience() != null && jwt.getAudience().contains(expectedAudience)
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(
                                new OAuth2Error("invalid_token", "The required audience is missing", null));

        return new DelegatingOAuth2TokenValidator<>(defaultValidator, audienceValidator);
    }
}
