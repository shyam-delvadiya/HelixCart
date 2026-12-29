# Security Documentation

Security posture, decisions, and incident records for HelixCart.

## Security Principles

See `.rules/security-rules.md` for the full security policy.

## Current Security Posture (Phase 6 Complete)

| Control | Status | Notes |
|---------|--------|-------|
| No hardcoded secrets | ✅ | `.env.example` pattern enforced |
| `.gitignore` covers secrets | ✅ | `.env`, `*.pem`, `*.key` excluded |
| Container runs as non-root | ✅ | `appuser` in Dockerfile; `restricted` Pod Security in K8s/Helm |
| Multi-stage Docker build | ✅ | No build tools in runtime image |
| Trivy scan in CI | ✅ | **Enforced hard gate** (`CRITICAL,HIGH`, `ignore-unfixed: true`, `exit-code: '1'`); SHA-pinned to `v0.36.0` |
| Semgrep SAST in CI | ✅ | **Enforced hard gate** on pull requests (`p/java`, `p/spring`, `p/owasp-top-ten`) |
| OWASP Dependency Check in CI | ✅ | **Enforced hard gate** (`-DfailBuildOnCVSS=7`) |
| JWT validation | ✅ | Zitadel OAuth2 resource server wired behind `HELIXCART_AUTH_JWT_ENABLED` / `HELIXCART_GATEWAY_JWT_ENABLED`; enforces `iss` and optional `aud` validation |
| Catalog & Inventory authorization | ✅ | RBAC enforced (`ADMIN` for writes, authenticated for reads) via `SecurityConfig` and `HelixCartJwtAuthenticationConverter` |
| Kubernetes network isolation | ✅ | Zero-trust `NetworkPolicy` (`default-deny-ingress` + explicit allowlists) |
| External secrets pattern | ✅ | Kubernetes/Helm reference external Secrets via `secretKeyRef` |
| Security runbooks | ✅ | `docs/runbooks/security-incident-response.md` & `docs/runbooks/vulnerability-management.md` |

## Dependency Version Policy

All third-party dependencies are kept at the latest patched release. The OWASP Dependency Check gate in CI enforces this — builds fail on any CVE with CVSS ≥ 7.0.

### Key dependency versions (as of 2026-12-29)

| Dependency | Version | Managed by |
|---|---|---|
| Spring Boot | 4.2.1 | `pom.xml` parent *(OSS support through 2027-12-31)* |
| Spring Cloud | 2026.0.1 | `gateway/helixcart-gateway/pom.xml` BOM |
| Spring Security | via Boot BOM | auto via Spring Boot parent (7.x) |
| Spring Framework | via Boot BOM | auto via Spring Boot parent (7.0.x) |
| Apache Tomcat (embedded) | via Boot BOM | auto via Spring Boot parent (11.0.x) |
| Netty | via Boot BOM | auto via Spring Boot parent (4.2.x) |
| PostgreSQL JDBC | via Boot BOM | auto via Spring Boot parent |
| springdoc-openapi | 3.3.1 | explicit in `pom.xml` (Boot 4.x line) |
| logstash-logback-encoder | 9.0 | explicit in `pom.xml` (Jackson 3 native) |
| ArchUnit | 1.5.1 | `archunit-junit6` (JUnit 6 Platform) |

> Spring Boot's BOM manages most transitive versions automatically when the parent is updated. Only dependencies outside the BOM (`springdoc-openapi`, `logstash-logback-encoder`, `archunit-junit6`) declare explicit versions.

### OWASP Suppression File

CVEs with no upstream fix or confirmed false positives are tracked in `services/helixcart-app/owasp-suppressions.xml`. Each suppression includes the reason and date added. Suppressions must be reviewed and removed when upstream patches become available.

### Trivy Action Supply Chain Note

`aquasecurity/trivy-action` was compromised in March 2026 (CVE-2026-33634) — 76 of 77 version tags were poisoned with credential-stealing malware. CI is SHA-pinned to the immutable `v0.36.0` release (`ed142fd0673e97e23eac54620cfb913e5ce36c25`, published 2026-04-22), which bundles `setup-trivy@v0.2.6` and Node.js 24 `actions/cache@v5.0.5`. Do not use `@master` or any floating tag.

## CI Secrets

The following secrets must be configured in GitHub repository settings under **Settings → Secrets and variables → Actions**:

| Secret | Required | Purpose | How to obtain |
|--------|----------|---------|---------------|
| `NVD_API_KEY` | Optional (recommended) | Speeds up OWASP Dependency Check by authenticating against the NVD API. Without it the scan still runs but is heavily rate-limited and slow. | Free — request at [nvd.nist.gov/developers/request-an-api-key](https://nvd.nist.gov/developers/request-an-api-key). Delivered by email within minutes. |
| `SEMGREP_APP_TOKEN` | Optional | Enables Semgrep Cloud dashboard and PR annotations. Without it Semgrep runs in OSS mode with no dashboard. | Create a free account at [semgrep.dev](https://semgrep.dev) and generate a token under Settings. |

> The CI pipeline degrades gracefully when these secrets are absent — scans still run, just without the enhanced features.

## Security Incidents

| Date | Incident | Severity | Resolution |
|------|----------|----------|-----------|
| *(none)* | | | |
