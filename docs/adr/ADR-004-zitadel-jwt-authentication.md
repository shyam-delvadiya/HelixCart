# ADR-004: Zitadel JWT Authentication

**Date:** 2026-05-31
**Status:** Accepted

---

## Context

Phase 2 requires authentication and role-based authorization for HelixCart APIs.
The platform needs an identity provider that supports standards-based JWT access
tokens, OpenID Connect discovery, JWKS key rotation, and external user
management without building a custom identity system.

---

## Decision

Use **Zitadel** as the identity provider and configure `helixcart-app` as an
OAuth2 resource server that validates JWT access tokens.

JWT validation is controlled by application configuration:

- `HELIXCART_AUTH_JWT_ENABLED`
- `ZITADEL_ISSUER_URI` (always validated against `iss` when set, even when `ZITADEL_JWKS_URI` is also configured)
- `ZITADEL_JWKS_URI`
- `HELIXCART_AUTH_AUDIENCE` (optional `aud` claim validation, e.g. Zitadel project ID)
- `HELIXCART_AUTH_PRINCIPAL_CLAIM`
- `HELIXCART_AUTH_ROLES_CLAIM`

Application roles are mapped from JWT claims into Spring Security authorities
using the `ROLE_` prefix.

---

## Rationale

1. **Avoid custom identity infrastructure.** Authentication is security-critical
   and should use a standards-based provider instead of homegrown password and
   token handling.
2. **OIDC/JWT compatibility.** Spring Security integrates cleanly with OpenID
   Connect issuers and JWKS-backed token verification.
3. **Role-based access control.** Zitadel project roles can be mapped into
   application roles such as `ADMIN` and `CUSTOMER`.
4. **Environment flexibility.** JWT validation is enabled explicitly so local
   development and CI can run without a live identity provider.
5. **Future gateway compatibility.** Phase 3 can move JWT validation to the API
   gateway while preserving the same claims and role semantics.

---

## Alternatives Considered

| Option | Pros | Cons |
|--------|------|------|
| **Zitadel** (selected) | OIDC-native, external user management, project roles, JWKS support | Requires tenant configuration and role-claim mapping |
| **Keycloak** | Mature, self-hostable, OIDC support | Heavier operational footprint for this project stage |
| **Custom auth** | Full control | High security risk, large implementation burden |
| **No auth until gateway** | Simpler Phase 2 implementation | Leaves backend APIs without realistic security semantics |

---

## Consequences

### Positive

- Backend APIs can enforce authenticated access and role-based policies.
- No secrets are embedded in code; identity configuration is environment-driven.
- JWT signature and issuer validation use standard Spring Security resource-server support.
- Role extraction is isolated in the Auth module and can evolve with Zitadel claim
  shape (`urn:zitadel:iam:org:project:roles` or project-scoped
  `urn:zitadel:iam:org:project:<projectId>:roles`).

### Negative

- Local testing of real JWT validation requires a configured Zitadel tenant or
  test JWKS.
- Role claim shape must be documented and coordinated with identity-provider
  configuration.

### Risks

- Incorrect role claim mapping could grant too much or too little access.
- Mitigation: focused tests for role extraction, issuer/audience validation, and
  explicit endpoint policies.

---

## Review Trigger

Revisit this decision when:

- Auth validation moves to the API Gateway in Phase 3.
- A different identity provider is required.
- Service-to-service authentication is introduced.
- Role model grows beyond `ADMIN` and `CUSTOMER`.

---

## References

- Spring Security OAuth2 Resource Server documentation
- Zitadel OpenID Connect and project roles documentation
- `.rules/security-rules.md`
