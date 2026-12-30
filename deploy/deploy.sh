#!/usr/bin/env bash
#
# Runs ON the EC2 instance, shipped there by the CI pipeline via AWS SSM Run Command
# (.github/workflows/ci-cd.yml -> "Deploy to EC2 via SSM Run Command"). It never runs in CI.
#
# Responsibilities (all local to the instance, so no DB/Cognito secret ever leaves AWS):
#   1. Log in to ECR and pull the image tag CI just pushed.
#   2. Rebuild the container env-file from SSM Parameter Store (SecureString values decrypted
#      on the instance via its instance-profile role).
#   3. Point the systemd unit at the new image and restart it.
#   4. Block until the app reports healthy, so a bad image fails the pipeline.
#
# Inputs (exported by the SSM command):
#   IMAGE       full ECR image reference including tag, e.g. <acct>.dkr.ecr.<region>.amazonaws.com/gym-backend:<sha>
#   AWS_REGION  region of the ECR repo and the SSM parameters
# Optional:
#   SSM_PREFIX  Parameter Store path holding the runtime config (default: /gym-backend)
set -euo pipefail

: "${IMAGE:?IMAGE must be set (full ECR image ref including tag)}"
: "${AWS_REGION:?AWS_REGION must be set}"
SSM_PREFIX="${SSM_PREFIX:-/gym-backend}"

ENV_DIR="/etc/gym-backend"
APP_ENV="${ENV_DIR}/app.env"       # docker --env-file: runtime config for the container
IMAGE_ENV="${ENV_DIR}/image.env"   # systemd EnvironmentFile: IMAGE=<ref>
CADDY_ENV="${ENV_DIR}/caddy.env"   # systemd EnvironmentFile: DOMAIN=<hostname> for the proxy
CADDYFILE="${ENV_DIR}/Caddyfile"   # Caddy config (reverse proxy -> localhost:8080)

install -d -m 700 "$ENV_DIR"

# 1. Authenticate Docker to ECR and pull the new image BEFORE touching the running container,
#    so a pull failure never takes the service down.
REGISTRY="${IMAGE%%/*}"
aws ecr get-login-password --region "$AWS_REGION" \
  | docker login --username AWS --password-stdin "$REGISTRY"
docker pull "$IMAGE"

# 2. Rebuild the runtime env-file from SSM Parameter Store. Every parameter stored under
#    $SSM_PREFIX becomes one VAR=value line (the leaf name is the variable name). Values are
#    single-line by contract (URLs, usernames, passwords, Cognito ids). SPRING_PROFILES_ACTIVE
#    is forced to prod here and is not expected to live in Parameter Store.
umask 077
tmp_env="$(mktemp)"
printf 'SPRING_PROFILES_ACTIVE=prod\n' > "$tmp_env"
# Diagnostic (names only, never values): how many parameters the path returned.
PARAM_NAMES=$(aws ssm get-parameters-by-path \
  --path "$SSM_PREFIX" --recursive --with-decryption --region "$AWS_REGION" \
  --query 'Parameters[].Name' --output text || true)
echo "SSM path '$SSM_PREFIX' returned $(printf '%s\n' $PARAM_NAMES | grep -c . || true) parameter(s): $PARAM_NAMES"
aws ssm get-parameters-by-path \
  --path "$SSM_PREFIX" \
  --recursive \
  --with-decryption \
  --region "$AWS_REGION" \
  --query 'Parameters[].[Name,Value]' --output text \
  | while IFS=$'\t' read -r name value; do
      [ -n "$name" ] || continue
      printf '%s=%s\n' "${name##*/}" "$value" >> "$tmp_env"
    done
install -m 600 "$tmp_env" "$APP_ENV"
rm -f "$tmp_env"
echo "Env keys written: $(cut -d= -f1 "$APP_ENV" | paste -sd' ' -)"

# 3. Resolve the public HTTPS hostname and (re)install the Caddy reverse proxy.
#    Hostname priority (nothing is hardcoded):
#      a) SSM Parameter Store /gym-backend/DOMAIN  -> set this to your real domain to switch.
#      b) else derive a free <ip-with-dashes>.sslip.io name from the instance's public IP.
#    sslip.io resolves that name to the IP automatically, so Caddy can obtain a real,
#    publicly-trusted Let's Encrypt certificate with no DNS records to manage.
DOMAIN="$(grep -E '^DOMAIN=' "$APP_ENV" | head -n1 | cut -d= -f2- || true)"
if [ -z "${DOMAIN:-}" ]; then
  IMDS_TOKEN="$(curl -sS -X PUT 'http://169.254.169.254/latest/api/token' \
    -H 'X-aws-ec2-metadata-token-ttl-seconds: 300' || true)"
  PUBLIC_IP="$(curl -sS -H "X-aws-ec2-metadata-token: ${IMDS_TOKEN}" \
    http://169.254.169.254/latest/meta-data/public-ipv4 || true)"
  if [ -z "${PUBLIC_IP:-}" ]; then
    echo "ERROR: DOMAIN not set in SSM and the instance public IP could not be read from IMDS." >&2
    exit 1
  fi
  DOMAIN="${PUBLIC_IP//./-}.sslip.io"
  echo "DOMAIN not set in SSM; derived from public IP -> $DOMAIN"
else
  echo "DOMAIN from SSM Parameter Store -> $DOMAIN"
fi
printf 'DOMAIN=%s\n' "$DOMAIN" > "$CADDY_ENV"
chmod 600 "$CADDY_ENV"

# Caddy config: terminate HTTPS for $DOMAIN (automatic Let's Encrypt cert, persisted in the
# gym_caddy_data volume) and reverse-proxy to the app on localhost:8080. Kept identical to
# deploy/Caddyfile in the repo. {$DOMAIN} is Caddy's env-var syntax, expanded by Caddy at runtime.
cat > "$CADDYFILE" <<'CADDYFILE'
{
	# email {$ACME_EMAIL}
}

{$DOMAIN} {
	encode zstd gzip
	reverse_proxy localhost:8080
}
CADDYFILE
chmod 644 "$CADDYFILE"

# systemd units. deploy.sh owns both so the running instance always matches the repo; kept in
# sync with deploy/gym-backend.service and deploy/caddy.service. The app binds 127.0.0.1 only
# (no public 8080); Caddy (host network) is the sole public entrypoint on 80 + 443.
cat > /etc/systemd/system/gym-backend.service <<'UNIT'
[Unit]
Description=Gym backend (Spring Boot container)
Requires=docker.service
After=docker.service network-online.target
Wants=network-online.target

[Service]
EnvironmentFile=/etc/gym-backend/image.env
Restart=always
RestartSec=5
TimeoutStopSec=40
ExecStartPre=-/usr/bin/docker rm -f gym-backend
ExecStart=/usr/bin/docker run --rm --name gym-backend \
  -p 127.0.0.1:8080:8080 \
  --env-file /etc/gym-backend/app.env \
  ${IMAGE}
ExecStop=/usr/bin/docker stop gym-backend

[Install]
WantedBy=multi-user.target
UNIT

cat > /etc/systemd/system/caddy.service <<'UNIT'
[Unit]
Description=Caddy HTTPS reverse proxy for gym-backend
Requires=docker.service
After=docker.service network-online.target gym-backend.service
Wants=network-online.target

[Service]
EnvironmentFile=/etc/gym-backend/caddy.env
Restart=always
RestartSec=5
TimeoutStopSec=30
ExecStartPre=-/usr/bin/docker rm -f gym-caddy
ExecStart=/usr/bin/docker run --rm --name gym-caddy \
  --network host \
  -e DOMAIN=${DOMAIN} \
  -v /etc/gym-backend/Caddyfile:/etc/caddy/Caddyfile:ro \
  -v gym_caddy_data:/data \
  -v gym_caddy_config:/config \
  caddy:2
ExecStop=/usr/bin/docker stop gym-caddy

[Install]
WantedBy=multi-user.target
UNIT

# Pre-pull the proxy image so the first start is fast (non-fatal if the registry is briefly slow).
docker pull caddy:2 || true

# 4. Record the image the app unit should run, then restart both units onto the new config.
printf 'IMAGE=%s\n' "$IMAGE" > "$IMAGE_ENV"
chmod 600 "$IMAGE_ENV"
systemctl daemon-reload
systemctl enable gym-backend.service caddy.service >/dev/null 2>&1 || true
systemctl restart gym-backend.service
systemctl restart caddy.service

# 5. Wait for readiness. docker stop in the unit gives Spring its graceful-shutdown window,
#    so a brief gap here is expected while the new container boots and Flyway validates.
echo "Waiting for gym-backend to become healthy..."
for _ in $(seq 1 36); do
  if curl -fsS http://localhost:8080/actuator/health/readiness >/dev/null 2>&1; then
    echo "gym-backend is healthy on $IMAGE"
    # Report the proxy state (non-fatal). The TLS certificate is issued by Let's Encrypt on the
    # first HTTPS request and requires inbound 80 + 443 open to the internet; it can take a few
    # seconds. Public URL: https://$DOMAIN/
    echo "Caddy (HTTPS) status:"
    systemctl is-active caddy.service || true
    journalctl -u caddy.service -n 15 --no-pager || true
    echo "Public URL: https://$DOMAIN/"
    exit 0
  fi
  sleep 5
done

echo "ERROR: gym-backend did not become healthy within ~3 minutes." >&2
systemctl status gym-backend.service --no-pager || true
journalctl -u gym-backend.service -n 80 --no-pager || true
exit 1
