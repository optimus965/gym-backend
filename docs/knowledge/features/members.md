# Members

**Status: implemented.** `com.gymdesk.members`.

- `GET /orgs/{orgId}/members?branchId=&q=&includeArchived=` — scoped + searchable; requires
  `members.read` or (self) `self.profile.read`. Results filtered by `canSeeMember`
  (all/assigned/self) in addition to RLS.
- `POST /orgs/{orgId}/members` — requires `members.create` + branch reach; branch must
  belong to the org.
- `GET /members/{id}` — staff (visible) or self path.
- `PUT /members/{id}` — requires `members.update` + branch reach; identity/org/linked-user
  never reassigned; flipping `archived` additionally needs `members.archive`.
- `POST /members/{id}/archive` — requires `members.archive`.

`MemberLocator` resolves a member by id across only the caller's orgs (no RLS bypass) and
binds the tenant context. `MemberQueries` exposes report projections.
Related: [authorization](../architecture/authorization.md).
