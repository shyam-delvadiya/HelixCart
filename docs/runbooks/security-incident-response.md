# Runbook: Security Incident Response

**Service:** helixcart-app, helixcart-gateway, platform CI/CD
**Last Updated:** 2026-12-29

## Purpose

Provide a repeatable response checklist for suspected credential leaks, compromised dependencies/actions, unauthorized access, or active exploitation against HelixCart services.

## Prerequisites

- Access to GitHub repository settings (Security, Actions, Deployments).
- Access to cluster logs/metrics (OpenSearch / Prometheus) and Zitadel Admin Console.
- Read/write access to secrets manager or Kubernetes Secrets for rotation.

## Steps

1. **Triage and contain:**
   - Classify severity (SEV-1 active breach / leaked prod secret, SEV-2 exposed vulnerability / suspicious auth spikes, SEV-3 policy violation).
   - If a token, key, or password is exposed, revoke/rotate it immediately in Zitadel, PostgreSQL, Redis, or GitHub Actions Secrets — do not wait for a code fix.
   - If a CI workflow or third-party action is suspect (e.g., the March 2026 `trivy-action` incident `CVE-2026-33634`), disable the workflow or pin to a verified immutable commit SHA and audit recent runner logs.
2. **Preserve evidence:**
   - Capture relevant JSON logs filtered by `correlationId`, `service`, and timestamp before rotating pods.
   - Record affected commit SHAs, container image digests, and workflow run IDs.
   - Note any GitHub Advanced Security alerts or OWASP/Trivy SARIF outputs.
3. **Remediate:**
   - Patch the vulnerability or remove leaked material on a `security/` branch and ship via pull request.
   - If a secret was committed to Git history, rotate the secret first, then evaluate history rewrite if required.
   - Redeploy affected services via ArgoCD/Helm and verify new image digests are running.
4. **Post-incident review:**
   - Record the incident in `docs/security/README.md` under **Security Incidents**.
   - Create a postmortem in `docs/postmortems/` documenting timeline, root cause, impact, and preventative controls.

## Verification

- Old credentials fail authentication against Zitadel / PostgreSQL / Redis.
- All CI security gates (`sast`, `dependency-scan`, `container`, `container-gateway`) pass on `main`.
- Prometheus `HelixCartHighErrorRate` and `HelixCartServiceDown` alerts are clear.
- No unexpected traffic or auth failures appear in OpenSearch logs.

## Rollback

- Do **not** roll back a credential revocation or security patch to restore a compromised version.
- If a remediation introduces a functional regression, deploy a forward fix on a `security/` branch while keeping compromised versions blocked.

## Escalation

- Escalate SEV-1 incidents immediately to the repository owner / platform security lead and revoke external access tokens before continuing investigation.
