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

# 3. Record the image the unit should run, then restart onto it.
printf 'IMAGE=%s\n' "$IMAGE" > "$IMAGE_ENV"
chmod 600 "$IMAGE_ENV"
systemctl restart gym-backend.service

# 4. Wait for readiness. docker stop in the unit gives Spring its graceful-shutdown window,
#    so a brief gap here is expected while the new container boots and Flyway validates.
echo "Waiting for gym-backend to become healthy..."
for _ in $(seq 1 36); do
  if curl -fsS http://localhost:8080/actuator/health/readiness >/dev/null 2>&1; then
    echo "gym-backend is healthy on $IMAGE"
    exit 0
  fi
  sleep 5
done

echo "ERROR: gym-backend did not become healthy within ~3 minutes." >&2
systemctl status gym-backend.service --no-pager || true
journalctl -u gym-backend.service -n 80 --no-pager || true
exit 1
