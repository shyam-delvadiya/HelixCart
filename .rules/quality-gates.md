# Quality Gates

## Purpose

Quality gates define the minimum bar before code is merged. They convert the project rules into concrete checks.

## Required Before Merge

Every pull request must pass:

| Gate | Command / Check |
|------|------------------|
| Compile and tests | `./mvnw verify` from `services/helixcart-app` |
| Application context | Testcontainers-backed Spring context test |
| Docker build | Build `services/helixcart-app/Dockerfile` |
| Dependency scan | OWASP Dependency Check |
| Static analysis | Semgrep Java/Spring/OWASP rules |
| Container scan | Trivy image scan |
| Infrastructure | Helm strict lint, Kustomize build, and `kubeconform -strict` validation |
| Documentation | Relevant README, ADR, runbook, or roadmap updates |

## Branch Protection

- `main` is protected.
- Do not commit directly to `main`.
- All changes must be made on a feature, fix, docs, infra, chore, or security branch.
- Changes reach `main` only through a merge request or pull request.
- Local hooks block direct commits on `main`; remote branch protection should also be enabled in the Git hosting platform.

## Pre-Commit Precheck (Mandatory)

Before every commit, verify changes thoroughly so CI passes on the first run:

1. Read every referenced class, configuration key, domain invariant, and existing manifest before writing code or YAML.
2. Never make parallel edits to the same file (prevents dropped imports or overwritten edits).
3. Run every available local validator before staging (e.g., `./mvnw verify`, `javac`, `helm lint --strict`, `kubectl kustomize`, `kubeconform -strict`, `docker compose config --quiet`, YAML/syntax/secret checks).
4. Review `git status` and full `git diff` before committing to catch typos, unintended edits, tabs, or hardcoded secrets.
5. If a tool cannot run in the current environment (e.g., offline Maven repo or missing CLI), document that explicitly in the PR and rely on CI to verify it.

## Local Verification

Before opening a PR:

```bash
cd services/helixcart-app
./mvnw verify
docker build -t helixcart-app:local .

# Infrastructure checks (when touching infrastructure/)
helm lint --strict infrastructure/helm/helixcart-app
helm lint --strict infrastructure/helm/helixcart-gateway
kubectl kustomize infrastructure/kubernetes/base | kubeconform -strict -summary
kubectl kustomize infrastructure/kubernetes/overlays/dev | kubeconform -strict -summary
```

If Docker or cluster tooling is unavailable, say so in the PR and rely on CI for validation.

## CI Policy

- Unit and integration tests run on every push and pull request.
- SAST runs on pull requests.
- Dependency scans run on pull requests and mainline pushes.
- Container build and image scanning run on pull requests and mainline pushes.
- Infrastructure validation (`helm lint --strict`, `kubectl kustomize`, `kubeconform`) runs on every push and pull request.
- Security checks (OWASP Dependency Check `CVSS >= 7.0`, Semgrep SAST, and Trivy fixable `CRITICAL,HIGH`) are enforced as hard CI gates (Phase 6).

## Merge Readiness Checklist

- [ ] Work is on a non-`main` branch.
- [ ] Pre-commit precheck completed and `git diff` reviewed.
- [ ] Tests pass locally or the reason they could not run is documented.
- [ ] CI passes (including `validate-infra` when touching `infrastructure/`).
- [ ] New behavior has focused tests.
- [ ] Public APIs are reflected in OpenAPI documentation.
- [ ] Operationally meaningful changes update runbooks or docs.
- [ ] Architecture changes include an ADR.
- [ ] No secrets, credentials, or local-only files are included.
