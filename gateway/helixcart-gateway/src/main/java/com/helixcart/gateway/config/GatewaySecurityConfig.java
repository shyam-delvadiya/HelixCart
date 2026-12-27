package com.helixcart.gateway.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoders;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.util.StringUtils;

/**
 * Reactive Spring Security configuration for the API Gateway.
 *
 * <p>When {@code helixcart.gateway.auth.jwt.enabled=true}, all non-actuator
 * routes require a valid JWT with issuer validation always enforced (even when
 * {@code jwk-set-uri} is provided) and optional audience validation.
 */
@Configuration
@EnableWebFluxSecurity
@EnableConfigurationProperties(GatewayAuthProperties.class)
public class GatewaySecurityConfig {

    @Bean
    public SecurityWebFilterChain springSecurityFilterChain(
            ServerHttpSecurity http,
            GatewayAuthProperties authProperties) {
        http
            .csrf(ServerHttpSecurity.CsrfSpec::disable)
            .authorizeExchange(exchanges -> {
                exchanges.pathMatchers(
                        "/actuator/health",
                        "/actuator/health/**",
                        "/actuator/prometheus"
                ).permitAll();

                if (authProperties.isEnabled()) {
                    exchanges.anyExchange().authenticated();
                } else {
                    exchanges.anyExchange().permitAll();
                }
            });

        if (authProperties.isEnabled()) {
            http.oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));
        }

        return http.build();
    }

    @Bean
    @ConditionalOnProperty(prefix = "helixcart.gateway.auth.jwt", name = "enabled", havingValue = "true")
    public ReactiveJwtDecoder reactiveJwtDecoder(GatewayAuthProperties authProperties) {
        ReactiveJwtDecoder decoder;
        if (StringUtils.hasText(authProperties.getJwkSetUri())) {
            decoder = NimbusReactiveJwtDecoder.withJwkSetUri(authProperties.getJwkSetUri()).build();
        } else if (StringUtils.hasText(authProperties.getIssuerUri())) {
            decoder = ReactiveJwtDecoders.fromIssuerLocation(authProperties.getIssuerUri());
        } else {
            throw new IllegalStateException(
                    "Gateway JWT authentication is enabled, but neither issuer-uri nor jwk-set-uri is configured");
        }

        if (decoder instanceof NimbusReactiveJwtDecoder nimbusDecoder) {
            nimbusDecoder.setJwtValidator(buildJwtValidator(authProperties));
        }

        return decoder;
    }

    static OAuth2TokenValidator<Jwt> buildJwtValidator(GatewayAuthProperties authProperties) {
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
