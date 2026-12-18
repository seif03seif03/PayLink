#!/usr/bin/env bash
set -euo pipefail

: "${PAYLINK_IMAGE:?Set PAYLINK_IMAGE to a release image}"

docker compose -p paylink-production -f docker-compose.deploy.yml up -d --no-build --force-recreate

for attempt in {1..30}; do
  if curl --fail --silent --show-error --max-time 2 http://127.0.0.1:8080/actuator/health | grep -Eq '"status"[[:space:]]*:[[:space:]]*"UP"'; then
    echo "Deployment healthy: ${PAYLINK_IMAGE}"
    exit 0
  fi
  sleep 5
done

echo "Deployment health check failed: ${PAYLINK_IMAGE}" >&2
docker compose -p paylink-production -f docker-compose.deploy.yml logs --tail=100 app >&2
exit 1
