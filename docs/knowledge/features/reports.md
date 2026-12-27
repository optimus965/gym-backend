# Reports

**Status: implemented.** `com.gymdesk.reports`. Scoped read-model aggregation.

- `GET /orgs/{orgId}/reports/summary` — requires `reports.view`. Returns:
  - `membersByStatus` — counts of active/expiringSoon/expired/noMembership/archived over
    members the caller can see;
  - `recordedThisMonth` — sum of payments this calendar month (gym timezone) over branches
    the caller can act on, as Money;
  - `checkinsLast7Days` — 7 integers, oldest→newest, over reachable branches.

Consumes `MemberQueries`, `MembershipQueries`, `PaymentQueries`, `AttendanceQueries`,
`OrganizationQueries` — never other modules' repositories.
