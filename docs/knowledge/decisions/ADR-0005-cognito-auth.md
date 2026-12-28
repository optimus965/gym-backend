# ADR-0005: AWS Cognito auth + self-service onboarding

**Status: accepted (2026-12-28).** Supersedes [ADR-0002](ADR-0002-auth.md).

## Context
Moving toward a real production deploy. The demo login accepted any password for any known
account (`demo-accept-any-password`) — unsafe on a public endpoint. A real IdP was needed, and
a related gap surfaced: there was **no self-service onboarding** — users/orgs/branches/owner
roles existed only in the demo seed, so a new gym could not come into being. Product owner
chose AWS Cognito and the full onboarding spine (invitations/QR deferred).

## Decision
**Auth.** The backend is a pure OAuth2 **Resource Server**. It validates Cognito-issued JWTs
against the user-pool JWKS (asymmetric, discovered from `app.security.cognito.issuer-uri`),
checking signature, issuer, expiry and the app-client audience (`client_id` on access tokens
or `aud` on id tokens, via `CognitoAudienceValidator`). Cognito owns sign-in, password reset,
MFA and refresh-token rotation/revocation. The Cognito `sub` **is** the global user id
(`CurrentUser` returns it). No tokens are minted here; `/auth/login` and `TokenService` are
gone. `/auth/logout` remains as a symmetric no-op (the client discards tokens / revokes refresh
at Cognito). Effective permissions are still resolved from authoritative grant state every
request — never from token claims.

**Onboarding (atomic).** `POST /orgs` lets any authenticated user create an organization and
become its owner, with no platform-admin involvement. In one transaction it: provisions the
user account (JIT), creates the org + `GymSettings` + first branch under the new tenant's RLS
context, and grants the protected Gym Owner role organization-wide. `POST /orgs/{orgId}/branches`
adds further branches (`branches.manage`). `/me` tolerates a not-yet-onboarded caller (returns
the token identity + empty grants) so the client can route into onboarding.

## Key implementation notes
- **Module boundaries stay acyclic.** Onboarding lives in `organizations`. It provisions the
  user through a new `AccountProvisioning` SPI *declared in organizations, implemented by
  identity* — mirroring `BranchDirectory`/`UserDirectory`. Edges: `identity → organizations`,
  `identity → authorization`, `organizations → authorization` (a DAG; ArchUnit-enforced).
- **Owner grant bypasses delegated-grant checks.** `RoleService.bootstrapOrganizationOwner`
  inserts the Gym Owner grant without the `roles.assign`/anti-escalation checks — a
  self-onboarding user holds no permissions to delegate from. Documented as onboarding-only,
  `MANDATORY` propagation so it is atomic with org creation.
- **Unprovisioned ≠ unauthenticated.** `AccessService` no longer 401s when there is no user
  row; a valid token with no account yields an empty, deny-by-default context (403 on scoped
  endpoints), while `/me` and onboarding still work.
- **Tests need no live pool.** `TestJwt` mints locally-signed RS256 Cognito-shaped tokens and
  `TestSecurityConfig` (profile `test`) supplies the matching decoder, so the real Resource
  Server filter chain is exercised. The production decoder is `@Profile("!test")`.

## Consequences
- **Config.** `COGNITO_ISSUER_URI` (and `COGNITO_CLIENT_ID`) required in every deployed
  environment; the app fails fast at startup without the issuer. Local dev needs a (dev)
  Cognito pool — there is no demo login fallback.
- **Infra still to do.** Provisioning the Cognito user pool + app client (PKCE, no secret) and
  the AWS deploy are the next roadmap steps. See [known issues](../known-issues.md).
- **Flutter contract.** `/auth/login` is removed; the app obtains tokens from Cognito
  (Authorization Code + PKCE) and calls `/me` then `POST /orgs` to onboard. Align token type
  (access vs id) with the Flutter team; the backend accepts either.
- **Deferred:** staff invitations, member join-codes/QR, resumable multi-step wizard state,
  explicit ownership-transfer endpoint.

Related: [onboarding](../features/onboarding.md),
[authorization](../architecture/authorization.md),
[tenant isolation](../architecture/tenant-isolation.md).
