# Organizations & workspace

**Status: implemented.** `com.gymdesk.organizations`.

Creation of organizations/branches is [self-service onboarding](onboarding.md)
(`POST /orgs`, `POST /orgs/{orgId}/branches`). This note covers the read/manage surface:

- `GET /orgs/{orgId}` — organization + [gym settings]; requires org membership.
- `PUT /orgs/{orgId}/settings` — edit attendance/dues policy, provisional flag, default plan
  duration; requires `settings.manage`. Currency/timezone are onboarding invariants, not
  editable here.
- `GET /orgs/{orgId}/branches` — branches; requires org membership.
- `POST /orgs/{orgId}/branches` — add a branch; requires `branches.manage`. See
  [onboarding](onboarding.md).
- `GET /orgs/{orgId}/plans?activeOnly=` — plans; requires `plans.read`.

Settings: `attendancePolicy` (both/staffOnly/selfOnly), `duesActivationPolicy`
(allowWithDues/requireFullPayment, **provisional** — `duesPolicyIsProvisional` true until a
human confirms the production default; not hardcoded), `defaultPlanDurationDays`,
`currencyCode`, `timezone`. Defaults: INR, Asia/Kolkata.

`OrganizationQueries` exposes a settings view to the attendance module.
Related: [tenant isolation](../architecture/tenant-isolation.md).
