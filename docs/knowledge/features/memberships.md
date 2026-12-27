# Memberships

**Status: implemented.** `com.gymdesk.memberships`. Date rules:
[membership lifecycle](../data/membership-lifecycle.md).

- `GET /members/{id}/memberships` — history, most recent first; staff or self read path.
- `POST /members/{id}/memberships` — create a term (`planId`, `startDate`); requires
  `memberships.create` + branch reach. Inclusive expiry; snapshots plan name + price.
- `POST /members/{id}/memberships/renew` — requires `memberships.renew`; server applies the
  start-date policy; appends a new row; pessimistic member lock guards concurrent renewals.

`MembershipQueries` exposes dues totals, active-on-date and report expiries to sibling
modules.
