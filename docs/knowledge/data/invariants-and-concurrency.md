# Data invariants & concurrency

How the database keeps data **correct** when many people act at once. An *invariant* is a
rule that must **always** be true. Different kinds of invariant need different guards — a
single tool (like a `version` column) does not cover all of them.

Related: [schema](schema.md) · [tenant isolation](../architecture/tenant-isolation.md) ·
[authorization](../architecture/authorization.md) · [membership lifecycle](membership-lifecycle.md)

---

## 1. Optimistic locking — the `version` column

### The problem it solves: the "lost update"

In a web/mobile app, **reading** a row (to show an edit screen) and **saving** it are two
separate requests, with a human thinking in between. No database lock is held across that gap
(you can't lock a row for the 5 minutes someone has a form open). So two people can read the
same row, then both save — and the second save silently overwrites the first.

```
Role "Receptionist":  name = "Receptionist",  version = 5

10:00:00  Meera opens it  → reads version 5   (transaction ends, nothing locked)
10:00:05  Arjun opens it  → reads version 5   (transaction ends, nothing locked)
          --- both looking at version 5, gap is NOT locked ---
10:02:00  Meera saves "Front Desk"      → version 6  ✅
10:03:00  Arjun saves "Reception Staff" → tries version 5 → ❌ 0 rows, rejected
```

### How `version` works

Every editable row carries a `version` number. Each save increments it and checks it:

```sql
UPDATE roles SET name = :new, version = 6
WHERE id = :id AND version = 5;   -- 0 rows matched if someone else already bumped it
```

Hibernate sees "0 rows updated" → throws `OptimisticLockException` → the app returns
**409 Conflict** (see [error catalog](../contracts/error-catalog.md)). The second person
refreshes, sees the current state, re-applies their change, and saves cleanly.

### Why "optimistic"

It assumes conflicts are **rare**: everyone edits freely, the clash is only caught at save
time. It does **not** lock the row while a human edits (that would be *pessimistic* locking
and would freeze other users). The small, visible rework for the second person is the whole
point: **a little rework >>> silently losing someone's work.**

### Key clarifications (common confusions)

- **A real row lock exists only during the actual `UPDATE` — milliseconds — not during the
  minutes a human edits.** The `version` column guards the long *unlocked* read→write gap.
- **IDs never change.** Only `version` increments, and only on the one row that was edited.
- **The two edits have no relationship to each other** — the *only* thing they share is the
  row. "Meera renames the role / Arjun renames the role" is the whole story.

### Why read + write can't just be one operation

Because a **human decision** sits between them, and you can't put a person inside a database
transaction. When there is **no** human — the computer derives the new value from the old —
you *can* do it atomically in one statement, and then you don't need `version`:

```sql
UPDATE roles SET version = version + 1 WHERE id = :id;  -- atomic, no gap, no version needed
```

| Situation | One atomic op? | Needs `version`? |
|---|---|---|
| Computer derives new value from old (`x = x + 1`) | ✅ yes | ❌ no |
| **Human** reads a screen, decides, saves later | ❌ no | ✅ yes |

### Where `version` belongs (and where it does not)

Put `version` on anything a human **edits over time**. Skip it on **insert-only** data.

| Table | Edited after creation? | Needs `version`? |
|---|---|---|
| members | yes (fix phone/email) | ✅ |
| memberships | yes (renew, cancel, pause) | ✅ |
| roles | yes (rename, change permissions) | ✅ |
| attendance | no (each scan = a new row) | ❌ |
| authorization_audit | no (append-only log) | ❌ |

---

## 2. Interconnected invariants (across rows / tables)

`version` only guards **one row edited by two people**. The more interesting rules span
**multiple rows or tables**, and need other guards.

### Invariant A — a branch must belong to the same org as the member in it

Cross-table tenant rule. A member in org A may only be assigned a branch in org A.

```
members:   Kavya    → org = A,  branch = branch_5
branches:  branch_5 → org = A          ✅ consistent
branches:  branch_9 → org = B          ❌ Kavya must NOT point here
```

Guard: **composite foreign key that includes `organization_id`**, so a cross-tenant link is
structurally impossible:

```sql
FOREIGN KEY (branch_id, organization_id) REFERENCES branches (id, organization_id)
```

### Invariant B — a role grant can't mix two orgs

A `user_roles` row links user → role → scope (org/branch). All pieces must agree on the org:
you can't grant org A's "admin" role but scope it to org B. Enforced by composite FKs plus the
`AccessService` checking the role's org matches the grant's org before inserting.
(CLAUDE.md §6: *prevent cross-tenant role assignment*.)

### Invariant C — "an org must always have at least one owner" (the hard one)

A rule about a **set of rows**, so `version` **cannot** protect it — the two actors edit
*different* rows, so there is no version clash. This is **write-skew**:

```
Org A has 2 owners: Arjun, Priya.

10:00  Admin 1 "remove Arjun" → checks: 2 owners, safe ✅
10:00  Admin 2 "remove Priya" → checks: 2 owners, safe ✅
10:01  Admin 1 removes Arjun → 1 owner left
10:02  Admin 2 removes Priya → 0 owners 💥  INVARIANT BROKEN
```

Both checks were individually correct but acted on **stale counts**. Guard:
**`SELECT … FOR UPDATE`** to lock the owner rows during check+delete (forcing the second actor
to wait and re-count), or **`SERIALIZABLE`** isolation (the DB aborts one transaction).
This is why CLAUDE.md §6 says *locks*, not just version. Implemented as last-owner protection
(see [roles](../features/roles.md)).

### Invariant D — no cross-tenant enrollment

A member in org A may only enroll in a plan owned by org A. Same guard as Invariant A — a
composite FK on `(plan_id, organization_id)` baking the tenant boundary into the key.

### Invariant E — a role is *either* a protected template *or* a custom tenant role

Already live on the `roles` table as `ck_roles_scope` — a multi-column **CHECK** constraint:

```
EITHER  (is_protected = true  AND organization_id IS NULL     AND default_key IS NOT NULL)
   OR   (is_protected = false AND organization_id IS NOT NULL AND default_key IS NULL)
```

A half-formed role (e.g. protected but with an org) can **never** exist in the table.

---

## 3. Picking the right guard per invariant

| Invariant type | Example | Tool |
|---|---|---|
| One row changed by two people | rename a role | **`version`** (optimistic lock) |
| One row must have a valid shape | role is template OR custom | **CHECK constraint** (`ck_roles_scope`) |
| Two rows must agree on tenant | member ↔ branch, member ↔ plan | **composite FK incl. `organization_id`** |
| No duplicate relationship | same user+role+scope twice | **composite UNIQUE** (`ux_user_roles_grant`) |
| A rule about a *set* of rows | "at least one owner" | **row locks (`FOR UPDATE`) / `SERIALIZABLE`** |

The craft of the schema is choosing the right guard for each rule, so a wrong state is
**impossible** rather than merely unlikely. See CLAUDE.md §5 (tenant isolation), §6
(authorization), §8 (domain correctness & persistence).

> Note on IDs in demo data: readable primary keys like `user.admin` / `member.kavya` are
> **seed-only conveniences** (the `.` is just a character in a string, not a Postgres feature).
> Production IDs are opaque (UUIDs / OIDC subject ids) and encode no role or org.
