# Membership lifecycle

**Status: implemented** in `MembershipPolicy` (pure domain, injected `today`/dates) and
`MembershipService`. The server is authoritative; the client previews with the same rules.

## Terms & inclusive expiry

- `expiryDate = startDate + (durationDays - 1)` — inclusive. A 30-day term from Jan 1
  expires **Jan 30**; the member may attend on the expiry day.
- `active on date ⇔ startDate ≤ date ≤ expiryDate`.
- A renewal **inserts a new `memberships` row** (never mutates history). `planName` and
  `priceCharged` are **snapshots** at purchase, so later plan edits don't rewrite past terms.

## Renewal start-date policy

- Early/on-time (`renewalDate ≤ currentExpiry`): new start = `currentExpiry + 1` (no paid
  days lost).
- Late (`renewalDate > currentExpiry`): new start = `renewalDate` (lapsed gap not back-billed).
- No current term: start on the given date.

Concurrency: create/renew take a pessimistic write lock on the member row
(`MemberJpaRepository.findForUpdate`) so racing renewals cannot create duplicate overlapping
terms.

## Derived status (never stored)

`archived` > `expired` (today > expiry) > `expiringSoon` (0–6 days to expiry, i.e. within 7
inclusive) > `active`; `noMembership` when none. Used by [reports](../features/reports.md).

## Dues

`dues = Σ priceCharged across terms − Σ payments`, clamped at 0. See
[payments](../features/payments.md).

## Attendance eligibility

"Active today" for check-in considers **any** term covering today (not only the latest),
so an early renewal — which adds a future-dated term — never makes a member who is still
within their prior term ineligible. See [attendance](../features/attendance.md).

Related: [memberships](../features/memberships.md) · [tenant isolation](../architecture/tenant-isolation.md).
