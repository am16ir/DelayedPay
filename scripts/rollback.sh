#!/usr/bin/env bash
set -euo pipefail

TARGET_TAG="${1:-}"
if [[ -z "$TARGET_TAG" && -f ".last_good_tag" ]]; then
  TARGET_TAG="$(tr -d '[:space:]' < .last_good_tag)"
fi

if [[ -z "$TARGET_TAG" ]]; then
  echo "Usage: ./scripts/rollback.sh <image-tag>"
  exit 1
fi

docker image inspect "delayedpay-app:${TARGET_TAG}" >/dev/null 2>&1 || {
  echo "Image delayedpay-app:${TARGET_TAG} not found locally."
  exit 1
}

APP_IMAGE_TAG="$TARGET_TAG" docker compose up -d --no-build app
curl -fsS --retry 12 --retry-delay 5 --retry-connrefused \
  "http://localhost:${APP_PORT:-8080}/actuator/health/readiness"
echo
echo "Rolled back to delayedpay-app:${TARGET_TAG}"