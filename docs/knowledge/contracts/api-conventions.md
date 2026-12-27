# API conventions

**Status: implemented.** Base path is unversioned at the demo stage but structured to move
to `/api/v1` (a versioning decision pending product sign-off — see
[known issues](../known-issues.md)). Hand-maintained surface:
[`docs/api/openapi.yaml`](../../api/openapi.yaml). A generated, always-current OpenAPI document
is also served at `/v3/api-docs` (springdoc), behind authentication like every other endpoint,
and is pinned by `OpenApiContractTest`.

## Wire formats

- **JSON** field names are camelCase, matching the client DTOs.
- **Money**: `{"minorUnits": 150000, "currencyCode": "INR"}` (integer minor units).
- **Calendar dates**: `"YYYY-MM-DD"` (membership start/expiry, payment/attendance date).
- **Event timestamps**: UTC ISO-8601 (`createdAtUtc`, `timestampUtc`).

## Status codes

- `200` read / update, `201` create, `204` no-content (logout, archive, delete role).
- `400` malformed/unknown field, `422` domain validation / not-eligible, `401`
  unauthenticated, `403` denied (permission/scope/ownership), `404` not found/concealed,
  `409` conflict (duplicate attendance, idempotency replay mismatch, role in use).

## Errors

RFC 9457 ProblemDetail with stable `code` + `requestId`. See
[error catalog](error-catalog.md).

## Correlation headers

- Response `X-Request-ID` — server-generated id (also in error bodies and logs).
- Request `X-Operation-ID` — optional, bounded/sanitized client operation id (never trusted
  for authorization).
- `Idempotency-Key` — on `POST /members/{id}/payments`; bounded format; replay with same
  payload returns the recorded payment, different payload → 409. See
  [payments](../features/payments.md).

## Auth

Bearer JWT (HS256 demo). `POST /auth/login` → `{user, token}`; send
`Authorization: Bearer <token>` on all other endpoints. See
[ADR-0002](../decisions/ADR-0002-auth.md).

## Endpoints (summary)

`/auth/login`, `/auth/logout`, `/me`; `/orgs/{orgId}` (+ `/settings`, `/branches`,
`/plans`, `/members`, `/attendance`, `/roles`, `/reports/summary`); `/members/{id}`
(+ `/archive`, `/memberships`, `/memberships/renew`, `/payments`, `/dues`, `/attendance`);
`/roles/{id}/permissions`, `/roles/{id}`.
