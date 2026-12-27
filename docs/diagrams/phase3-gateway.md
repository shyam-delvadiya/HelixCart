# Diagram: Phase 3 API Gateway Architecture

```mermaid
graph TB
    Client["Client (Browser / API Consumer)"]

    subgraph Edge["Edge Layer"]
        GW["helixcart-gateway (:8082)\nSpring Cloud Gateway WebFlux\n• Correlation ID\n• JWT Validation (Zitadel)\n• Redis Rate Limiting"]
    end

    subgraph Identity["Identity Provider"]
        Zitadel["Zitadel v4 (:8081)\nOIDC Discovery / JWKS"]
    end

    subgraph Core["Core Backend"]
        subgraph App["helixcart-app (:8080)"]
            direction TB
            API["REST API Layer\n/api/v1/products, /categories\n/api/v1/inventory, /api/v1/orders"]
            Modules["Domain Modules\nauth | catalog | order | inventory"]
            API --> Modules
        end

        PG[("PostgreSQL 16\nPrimary Database")]
        Redis[("Redis 7\nCache & Rate Limits")]
    end

    Client -->|"HTTP / Bearer JWT\nX-Correlation-ID"| GW
    GW -.->|"JWKS / OIDC"| Zitadel
    GW -->|"Rate Limit Buckets"| Redis
    GW -->|"Routed HTTP\nX-Correlation-ID"| API
    App -->|"JDBC / JPA\nFlyway V1-V2"| PG
    App -->|"Spring Cache"| Redis
```

## Notes

- All `/api/v1/products/**`, `/api/v1/categories/**`, `/api/v1/inventory/**`, and `/api/v1/orders/**` routes have explicit gateway definitions so individual modules can later be pointed at extracted services without changing client URLs.
- Local ports avoid collisions: `helixcart-app` (`8080`), `Zitadel` (`8081`), `helixcart-gateway` (`8082`).
- `helixcart-app` continues enforcing RBAC as defense-in-depth during Phase 3.
