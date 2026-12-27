package com.helixcart.config;

import com.helixcart.auth.infrastructure.AuthProperties;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecurityConfigTest {

    private final SecurityConfig securityConfig = new SecurityConfig();

    @Test
    void jwtDecoder_withoutIssuerOrJwks_throwsIllegalStateException() {
        AuthProperties properties = new AuthProperties();
        properties.setEnabled(true);

        assertThatThrownBy(() -> securityConfig.jwtDecoder(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("neither issuer-uri nor jwk-set-uri");
    }

    @Test
    void buildJwtValidator_withIssuerUri_acceptsMatchingIssuerAndRejectsMismatch() {
        AuthProperties properties = new AuthProperties();
        properties.setIssuerUri("http://localhost:8081");
        properties.setJwkSetUri("http://localhost:8081/oauth/v2/keys");

        OAuth2TokenValidator<Jwt> validator = SecurityConfig.buildJwtValidator(properties);

        assertThat(validator.validate(jwt("http://localhost:8081", List.of("helixcart"))).hasErrors()).isFalse();
        assertThat(validator.validate(jwt("https://evil.example.com", List.of("helixcart"))).hasErrors()).isTrue();
    }

    @Test
    void buildJwtValidator_withAudience_enforcesExpectedAudience() {
        AuthProperties properties = new AuthProperties();
        properties.setIssuerUri("http://localhost:8081");
        properties.setAudience("project-123");

        OAuth2TokenValidator<Jwt> validator = SecurityConfig.buildJwtValidator(properties);

        assertThat(validator.validate(jwt("http://localhost:8081", List.of("project-123"))).hasErrors()).isFalse();
        assertThat(validator.validate(jwt("http://localhost:8081", List.of("other-project"))).hasErrors()).isTrue();
        assertThat(validator.validate(jwt("http://localhost:8081", null)).hasErrors()).isTrue();
    }

    private Jwt jwt(String issuer, List<String> audience) {
        Instant now = Instant.now();
        Jwt.Builder builder = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .issuedAt(now.minusSeconds(10))
                .expiresAt(now.plusSeconds(300))
                .subject("user-123")
                .issuer(issuer);
        if (audience != null) {
            builder.audience(audience);
        } else {
            builder.claims(claims -> claims.putAll(Map.of("sub", "user-123")));
        }
        return builder.build();
    }
}
