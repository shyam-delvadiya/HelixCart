package com.helixcart.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT validation configuration for the API Gateway.
 *
 * <p>Disabled by default so local development and CI can run without a live
 * Zitadel tenant.
 */
@ConfigurationProperties(prefix = "helixcart.gateway.auth.jwt")
public class GatewayAuthProperties {

    private boolean enabled;
    private String issuerUri;
    private String jwkSetUri;
    private String audience;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getIssuerUri() {
        return issuerUri;
    }

    public void setIssuerUri(String issuerUri) {
        this.issuerUri = issuerUri;
    }

    public String getJwkSetUri() {
        return jwkSetUri;
    }

    public void setJwkSetUri(String jwkSetUri) {
        this.jwkSetUri = jwkSetUri;
    }

    public String getAudience() {
        return audience;
    }

    public void setAudience(String audience) {
        this.audience = audience;
    }
}
