# Payments & dues

**Status: implemented.** `com.gymdesk.payments`. Payments are **business records only** —
no money is processed, and a recorded payment is never presented as a verified
payment-provider transaction.

- `GET /members/{id}/payments` — staff (`payments.read`) or self (`self.payments.read`).
- `GET /members/{id}/dues` — `Σ priceCharged − Σ payments`, clamped at 0; `dues.read` or self.
- `POST /members/{id}/payments` — requires `payments.record` + branch reach; `Idempotency-Key`
  header. Replay with the same payload returns the recorded payment; a different payload →
  409 `IDEMPOTENCY_CONFLICT`. The unique `(org, actor, operation, key)` constraint plus a
  shared transaction collapse concurrent retries to a single side effect.

Corrections (`payments.correct`) are owner-only by catalog design (no correction endpoint in
the current contract).
Related: [membership lifecycle](../data/membership-lifecycle.md).
