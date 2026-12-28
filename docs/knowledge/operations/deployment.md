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

## TLS
Not terminated yet: the instance serves HTTP on 8080 to start. Before real go-live, front it with
**Caddy/nginx + a domain** (automatic HTTPS) on the same instance, or move behind an ALB/CloudFront.
Tracked in [known issues](../known-issues.md).

## Not yet done
Rate limiting (next slice), tracing export, request-summary metrics, TLS termination. RDS backups +
restore drill before go-live. See [known issues](../known-issues.md).
