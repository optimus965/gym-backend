# ADR-0002: Demo auth, OIDC-ready

**Status: accepted (demo phase).**

## Context
The Flutter client posts email+password to `/auth/login` and expects `{user, token}`.
`CLAUDE.md` mandates real OIDC/OAuth2 eventually. The two must not block the client today.

## Decision
Implement `/auth/login` accepting any password for a known account (flag
`app.security.demo-accept-any-password`) and minting an HS256 JWT. Validate tokens with a
Resource Server `JwtDecoder` (issuer-checked). Keep all token issue/validate logic in
`TokenService` + `SecurityConfig`. Tokens carry identity only (subject, email,
platformAdmin) — **no** permission claims; effective access is resolved from authoritative
state every request.

## Consequences
Client works unchanged now. Swapping to an external OIDC provider is localized: set
`issuer-uri` on the resource server and replace `TokenService`/login. Demo flag must be
disabled and a real credential/OIDC flow wired before production (see
[known issues](../known-issues.md)).
