# Error catalog

**Status: implemented** in `com.gymdesk.shared.error`. All errors are RFC 9457
ProblemDetail responses with stable `code`, `requestId`, and (for validation) `fieldErrors`.
No SQL, stack traces, secrets, internal class names or other tenants' identifiers are ever
exposed. Unexpected failures are logged once at the boundary and returned as a generic 500.

| `code` | HTTP | Trigger | Safe client wording |
| --- | --- | --- | --- |
| `VALIDATION_FAILED` | 400/422 | bean validation, malformed body, unknown permission key | "One or more fields are invalid." |
| `UNAUTHENTICATED` | 401 | missing/invalid token; bad login | "Authentication required" / "Invalid email or password" |
| `ACCESS_DENIED` | 403 | missing permission / scope / ownership | "You do not have permission to perform this action" |
| `PROTECTED_ROLE_IMMUTABLE` | 403 | edit/delete a protected default role, or grant a platform permission to a tenant role | "Protected roles cannot be modified" |
| `NOT_FOUND` | 404 | resource absent or concealed from caller | "Resource not found" |
| `CONFLICT` | 409 | unique/constraint violation, optimistic lock | "The request conflicts with existing data." |
| `IDEMPOTENCY_CONFLICT` | 409 | Idempotency-Key reused with a different payload | "Idempotency key already used with a different request" |
| `ATTENDANCE_ALREADY_RECORDED` | 409 | second check-in for a member on the same day | "Attendance already recorded for today" |
| `MEMBERSHIP_RENEWAL_CONFLICT` | 409 | (reserved) concurrent renewal conflict | "The membership has changed. Refresh and try again." |
| `ROLE_IN_USE` | 409 | delete a custom role still assigned to users | "Role is assigned to users and cannot be deleted" |
| `ASSIGNMENT_EXISTS` | 409 | assign a role a user already holds in the same scope | "This role is already assigned in the same scope" |
| `OWNER_REQUIRED` | 409 | revoke the last Gym Owner grant in an organization | "The organization must keep at least one owner" |
| `ATTENDANCE_NOT_ELIGIBLE` | 422 | method disallowed by gym policy, or membership not active today | "Member is not eligible to check in" |
| `STORAGE_FAILURE` | 500 | storage error | "A storage error occurred" |
| `UNEXPECTED` | 500 | unhandled error (logged with cause + requestId) | "An unexpected error occurred" |

Client mapping (from the contract): 400/422 → validation, 401/403 → permission, 404 → not
found, 409 → conflict, 5xx/timeout → storage/unexpected.

Example:

```json
{ "type": "about:blank", "title": "The request conflicts with the current state",
  "status": 409, "code": "ATTENDANCE_ALREADY_RECORDED",
  "detail": "Attendance already recorded for today", "requestId": "req-..." }
```

Related: [api conventions](api-conventions.md) · [observability](../operations/observability.md).
