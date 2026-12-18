#!/usr/bin/env bash
set -euo pipefail

NEW_TAG="${1:?Usage: ./scripts/deploy.sh <image-tag>}"
APP_PORT="${APP_PORT:-8080}"
HEALTH_URL="http://localhost:${APP_PORT}/actuator/health/readiness"
STATE_FILE=".last_good_tag"
PREV_TAG=""

if [[ -f "$STATE_FILE" ]]; then
  PREV_TAG="$(tr -d '[:space:]' < "$STATE_FILE")"
fi

wait_for_health() {
  for i in $(seq 1 24); do
    if body="$(curl -fsS --max-time 5 "$HEALTH_URL" 2>/dev/null)" \
       && echo "$body" | grep -qE '"status"[[:space:]]*:[[:space:]]*"UP"'; then
      echo "Health check passed (attempt $i): $body"
      return 0
    fi
    echo "Waiting for health check ($i/24)..."
    sleep 5
  done
  return 1
}

echo "Building delayedpay-app:${NEW_TAG}..."
APP_IMAGE_TAG="$NEW_TAG" docker compose build app

echo "Deploying delayedpay-app:${NEW_TAG}..."
APP_IMAGE_TAG="$NEW_TAG" docker compose up -d --no-build

if wait_for_health; then
  echo "$NEW_TAG" > "$STATE_FILE"
  echo "Deploy succeeded: delayedpay-app:${NEW_TAG}"
  exit 0
fi

echo "Deploy FAILED for delayedpay-app:${NEW_TAG}. Recent logs:"
docker compose logs --tail=50 app || true

if [[ -n "$PREV_TAG" ]] && docker image inspect "delayedpay-app:${PREV_TAG}" >/dev/null 2>&1; then
  echo "Rolling back to delayedpay-app:${PREV_TAG}..."
  APP_IMAGE_TAG="$PREV_TAG" docker compose up -d --no-build app
  if wait_for_health; then
    echo "Rollback succeeded: delayedpay-app:${PREV_TAG} is healthy."
  else
    echo "Rollback finished but health check is still failing for delayedpay-app:${PREV_TAG}!"
  fi
else
  echo "No previous working image tag found for automatic rollback."
fi

exit 1