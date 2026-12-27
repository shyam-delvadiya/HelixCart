package com.helixcart.auth.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for JWT-based authentication.
 *
 * <p>JWT validation is disabled by default so local development can start
 * without a live Zitadel tenant. Environments that need real authentication
 * enable it explicitly and provide either an issuer URI or JWKS URI.
 */
@ConfigurationProperties(prefix = "helixcart.auth.jwt")
public class AuthProperties {

    /**
     * Enables Spring Security OAuth2 resource-server JWT validation.
     */
    private boolean enabled;

    /**
     * OpenID Connect issuer URI, for example a Zitadel issuer URL.
     * Always validated against the {@code iss} claim when configured, even if
     * {@code jwk-set-uri} is also specified.
     */
    private String issuerUri;

    /**
     * JWKS endpoint used to validate JWT signatures.
     */
    private String jwkSetUri;

    /**
     * Optional expected JWT audience ({@code aud} claim), e.g. the Zitadel
     * project ID. When blank, audience validation is skipped.
     */
    private String audience;

    /**
     * Claim used as the authenticated principal name.
     */
    private String principalClaim = "sub";

    /**
     * Claim containing application roles.
     *
     * <p>Zitadel commonly exposes project roles under
     * {@code urn:zitadel:iam:org:project:roles} (or project-scoped
     * {@code urn:zitadel:iam:org:project:<projectId>:roles}).
     */
    private String rolesClaim = "urn:zitadel:iam:org:project:roles";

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

    public String getPrincipalClaim() {
        return principalClaim;
    }

    public void setPrincipalClaim(String principalClaim) {
        this.principalClaim = principalClaim;
    }

    public String getRolesClaim() {
        return rolesClaim;
    }

    public void setRolesClaim(String rolesClaim) {
        this.rolesClaim = rolesClaim;
    }
}
