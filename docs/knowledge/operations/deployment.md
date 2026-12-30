# Deployment (CI/CD → single EC2 instance)

**Status: pipeline implemented; AWS resources to be provisioned by the owner.**

Container image + a GitHub Actions pipeline with a **test gate before deploy**. Target is a
**single EC2 instance** running the Spring Boot container under systemd, with **RDS PostgreSQL**
as the database. CI authenticates to AWS by **GitHub OIDC** (no stored long-lived keys) and
deploys **keylessly via AWS SSM Run Command** (no SSH). See
[ADR-0005](../decisions/ADR-0005-cognito-auth.md) for auth.

> Chosen for cost: a free-tier `t3.micro` is ~$0 for 12 months (~$8–15/mo after), versus App
> Runner / ECS-Fargate (~$50+/mo). Trade-off: we manage one small server.

## Pipeline — `.github/workflows/ci-cd.yml`
- **`test` job (gate):** on every push/PR to `main`, runs `./gradlew check` — unit + the
  Testcontainers PostgreSQL integration tests (RLS, Flyway, restricted role) + ArchUnit. Docker
  is available on `ubuntu-latest`, so Testcontainers runs for real. Deploy cannot start unless
  this is green (`needs: test`).
- **`deploy` job:** only on push to `main` after the gate. Builds the bootable jar, builds the
  image (`Dockerfile` copies the pre-built jar — no rebuild/network inside Docker), pushes to
  **ECR** (tags `:<git-sha>` and `:latest`), then ships `deploy/deploy.sh` to the instance over
  **SSM Run Command** and waits for it to report success. On the first run (before the instance
  exists) the deploy step is skipped with a notice — push the image, launch + bootstrap the
  instance, then add the `EC2_INSTANCE_ID` secret.

## On-instance pieces (version-controlled under `deploy/`)
- **`deploy/gym-backend.service`** — systemd unit. Runs `docker run --rm --name gym-backend -p
  8080:8080 --env-file /etc/gym-backend/app.env ${IMAGE}`; `${IMAGE}` comes from
  `/etc/gym-backend/image.env`. Installed **once** at instance launch (user-data below). If this
  file changes, re-copy it to the instance and `systemctl daemon-reload`.
- **`deploy/deploy.sh`** — shipped fresh to the instance by CI on every deploy. Logs in to ECR,
  pulls the new image, rebuilds `/etc/gym-backend/app.env` from **SSM Parameter Store** (decrypted
  locally), restarts the unit, and polls `/actuator/health/readiness` so a bad image fails the run.

## Production profile — `SPRING_PROFILES_ACTIVE=prod`
No insecure defaults: `APP_DB_URL/USER/PASSWORD`, `MIGRATION_DB_URL/USER/PASSWORD`,
`COGNITO_ISSUER_URI`, `COGNITO_CLIENT_ID` must all come from the environment or startup fails fast.
Flyway `validate` only; demo seed is never applied (local profile only). The profile is forced by
`deploy.sh`; the rest are read from Parameter Store.

## AWS resources the owner must create (billable; CI cannot create them)
1. **ECR repository** (e.g. `gym-backend`) in `ap-south-1`.
2. **RDS PostgreSQL** (16). Create the privileged migration role/db and let Flyway create the
   restricted `gym_app` role (V2) — or pre-create per [tenant isolation](../architecture/tenant-isolation.md).
3. **SSM Parameter Store** entries under `/gym-backend/` (SecureString for secrets):
   `/gym-backend/APP_DB_URL`, `/APP_DB_USER`, `/APP_DB_PASSWORD`, `/MIGRATION_DB_URL`,
   `/MIGRATION_DB_USER`, `/MIGRATION_DB_PASSWORD`, `/COGNITO_ISSUER_URI`, `/COGNITO_CLIENT_ID`.
4. **EC2 instance role (instance profile):** `AmazonSSMManagedInstanceCore` +
   `AmazonEC2ContainerRegistryReadOnly` + an inline policy allowing `ssm:GetParametersByPath` on
   `/gym-backend/*` and `kms:Decrypt` on the key protecting those SecureStrings.
5. **GitHub OIDC IAM role** trusted by `token.actions.githubusercontent.com` for this repo, with
   permissions: ECR push + `ssm:SendCommand` + `ssm:GetCommandInvocation`. (No `iam:PassRole`
   needed — SSM send-command does not pass the instance profile.)
6. **EC2 instance** (Amazon Linux 2023, `t3.micro`): Docker + the systemd unit installed via
   user-data; SSM Agent and AWS CLI v2 are preinstalled on AL2023. Security group: open the web
   port; allow the instance's SG to reach RDS.

### Instance bootstrap (EC2 user-data, once at launch)
```bash
#!/bin/bash
set -euo pipefail
dnf update -y
dnf install -y docker
systemctl enable --now docker
install -d -m 700 /etc/gym-backend
# Paste the contents of deploy/gym-backend.service here:
cat > /etc/systemd/system/gym-backend.service <<'UNIT'
...copy deploy/gym-backend.service verbatim...
UNIT
# A placeholder image.env so the unit is valid before the first deploy writes the real one:
echo 'IMAGE=' > /etc/gym-backend/image.env
systemctl daemon-reload
systemctl enable gym-backend.service   # started for real by the first CI deploy
```

## GitHub secrets (repo → Settings → Secrets and variables → Actions)
`AWS_ROLE_ARN`, `AWS_REGION` (`ap-south-1`), `ECR_REPOSITORY` (`gym-backend`),
`EC2_INSTANCE_ID` (add after the instance exists). DB + Cognito values live in SSM Parameter
Store, not in GitHub.

## First-deploy troubleshooting log (issues hit + fixes)
Real problems encountered standing up the pipeline against AWS, in the order they surfaced. Each
had to be fixed before the next became visible — the pipeline fails fast at each stage.

1. **`Could not assume role with OIDC: Not authorized to perform sts:AssumeRoleWithWebIdentity`**
   (the deploy job's "Configure AWS credentials" step). This one error masked **four** distinct causes,
   found one at a time:
   - **Account id written with dashes** in the role trust policy's `Federated` principal
     (`arn:aws:iam::6657-7763-9610:oidc-provider/...`). AWS account ids in an ARN must be the bare
     12 digits (`665777639610`); the console *displays* them dashed but ARNs reject dashes.
   - **`AWS_ROLE_ARN` secret value** couldn't be verified (masked). Set it to the exact ARN via
     `gh secret set AWS_ROLE_ARN` using `printf '%s'` (no trailing newline) to rule out typos.
   - **Root cause (the real one):** GitHub now embeds **immutable numeric ids** in the OIDC `sub`
     claim — `repo:optimus965@87187748/gym-backend@1513667002:ref:refs/heads/main` — so the common
     trust condition `sub = repo:owner/repo:*` never matches. Diagnosed by adding a temporary
     workflow step that decodes and prints only the token's `iss`/`aud`/`sub` (never the token).
   - **AWS now *requires*** a `:sub` or `:job_workflow_ref` condition scoped to the repo (it refuses
     to save a GitHub-federated trust policy without one, and a pure `:repository` condition was
     rejected). **Fix:** trust condition `StringEquals aud = sts.amazonaws.com` **plus**
     `StringLike sub = "repo:optimus965@87187748/gym-backend@1513667002:*"` (the immutable-id form).
   - Also verified: the OIDC identity provider `token.actions.githubusercontent.com` exists with
     audience `sts.amazonaws.com`; the role exists with no path; only one GitHub role.

2. **`AccessDeniedException ... not authorized to perform: ssm:GetParametersByPath`** (on the
   instance, assumed-role `gym-ec2-instance`). The instance role was missing Parameter Store read.
   **Fix:** inline policy `gymReadParams` allowing `ssm:GetParametersByPath`/`GetParameters`/
   `GetParameter` on `arn:aws:ssm:ap-south-1:<acct>:parameter/gym-backend*` + `kms:Decrypt`
   (condition `kms:ViaService = ssm.ap-south-1.amazonaws.com`). `AmazonSSMManagedInstanceCore` does
   **not** grant `GetParametersByPath`.

3. **`Could not resolve placeholder 'MIGRATION_DB_URL'`** — the container booted but had no config.
   `deploy.sh`'s diagnostic showed `SSM path '/gym-backend' returned 0 parameter(s)`: the SSM
   parameters had **not been created** (and must live in region `ap-south-1`, where the instance
   queries). **Fix:** create the 8 `/gym-backend/*` parameters (see the SSM list above) in
   `ap-south-1`. Prod profile has no defaults, so any missing var fails fast at startup.

4. **Database name** — the RDS *endpoint host* (`database-1.<id>.ap-south-1.rds.amazonaws.com`) is
   not the *database name*. The JDBC URL's trailing `/<db>` must name a database that exists; a
   PostgreSQL RDS created with a blank "initial database name" only has `postgres`. Confirm via RDS
   → Configuration → "DB name" and set the URL's trailing segment accordingly (or create the db).

**Debugging aids used:** `gh` CLI to read run logs (`gh run view --job <id> --log`) and re-run jobs
(`gh run rerun <id> --failed`); a temporary OIDC-claims debug step in the workflow; a names-only
Parameter Store diagnostic in `deploy.sh` (`SSM path ... returned N parameter(s)` / `Env keys
written: ...`). The debug step and extra diagnostics should be removed once the deploy is stable.

## TLS / HTTPS — Caddy reverse proxy (implemented)
HTTPS is terminated by a **Caddy** container on the same instance (automatic Let's Encrypt
certificate + auto-renewal), reverse-proxying to the app on `localhost:8080`. The app itself binds
`127.0.0.1:8080` only and is **not** reachable from the internet; Caddy is the sole public
entrypoint on 80 + 443.

- **Units (both owned by `deploy.sh`, re-written on every deploy, kept in sync with `deploy/`):**
  `gym-backend.service` (`-p 127.0.0.1:8080:8080`) and `caddy.service`
  (`--network host`, mounts `/etc/gym-backend/Caddyfile`, certs persisted in the `gym_caddy_data`
  Docker volume so restarts don't re-hit ACME rate limits).
- **Hostname (nothing hardcoded, one-line swappable):** `deploy.sh` resolves `DOMAIN` as
  (a) SSM `/gym-backend/DOMAIN` if set, else (b) a free `<ip-with-dashes>.sslip.io` name derived
  from the instance's public IP via IMDS. sslip.io maps that name to the IP with no DNS records, so
  Caddy gets a publicly-trusted cert immediately. **To move to a real domain:** point an A record at
  the Elastic IP, set SSM `/gym-backend/DOMAIN` to it, and redeploy — no code/config change.
- **Requires:** a **stable public IP** (allocate an **Elastic IP** and associate it, or the
  sslip.io name breaks on reboot) and security-group inbound **80 + 443** open to the internet;
  **8080 must NOT be open** publicly. `forward-headers-strategy: framework` in `application.yml`
  makes Spring honour Caddy's `X-Forwarded-Proto/Host/For`.
- **Cert issuance** happens on the first HTTPS request and needs inbound 80 reachable (ACME
  HTTP-01); it can take a few seconds. Current host: `https://65-1-53-124.sslip.io/`.

> sslip.io is a free third-party DNS service — fine for getting running and for testing, but for a
> public App Store / Play Store launch, switch `DOMAIN` to an owned domain (one SSM value) to drop
> the external DNS dependency.

## Not yet done
Rate limiting (next slice), tracing export, request-summary metrics. RDS backups +
restore drill before go-live. Move `DOMAIN` from the sslip.io default to an owned domain before a
public store launch. See [known issues](../known-issues.md).
