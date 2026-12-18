#!/usr/bin/env bash
set -euo pipefail

: "${PAYLINK_IMAGE:?Set PAYLINK_IMAGE to a release image}"
: "${PAYLINK_MOCK_IMAGE:?Set PAYLINK_MOCK_IMAGE to the release mock image}"
: "${PAYLINK_SEED_IMAGE:?Set PAYLINK_SEED_IMAGE to the release seed image}"

project="${PAYLINK_COMPOSE_PROJECT:-paylink-local-deploy}"
port="${PAYLINK_DEPLOY_PORT:-8080}"
compose=(docker compose -p "$project" -f docker-compose.deploy.yml)

for release_image in "$PAYLINK_IMAGE" "$PAYLINK_MOCK_IMAGE" "$PAYLINK_SEED_IMAGE"; do
  docker image inspect "$release_image" >/dev/null
done

if ! "${compose[@]}" up -d --no-build --wait --wait-timeout 180 db electroco aquaco topupnet app; then
  "${compose[@]}" ps -a >&2
  "${compose[@]}" logs --tail=100 >&2
  exit 1
fi
if ! "${compose[@]}" up -d --no-build --no-deps --force-recreate demo-data; then
  "${compose[@]}" logs --tail=100 demo-data >&2
  exit 1
fi

for attempt in {1..36}; do
  healthy=true
  for service in db electroco aquaco topupnet app; do
    id="$("${compose[@]}" ps -q "$service")"
    if [[ -z "$id" ]] || [[ "$(docker inspect -f '{{.State.Health.Status}}' "$id")" != healthy ]]; then
      healthy=false
    fi
  done
  seed_id="$("${compose[@]}" ps -aq demo-data)"
  seed_state="$(docker inspect -f '{{.State.Status}}:{{.State.ExitCode}}' "$seed_id")"
  if [[ "$seed_state" == exited:* && "$seed_state" != exited:0 ]]; then
    echo "Demo data initialization failed: $seed_state" >&2
    break
  fi
  if [[ "$healthy" == true && "$seed_state" == exited:0 ]] &&
      curl --fail --silent --max-time 2 "http://127.0.0.1:${port}/actuator/health" | grep -Eq '"status"[[:space:]]*:[[:space:]]*"UP"'; then
    echo "Deployment healthy: ${PAYLINK_IMAGE} (project ${project}, port ${port})"
    exit 0
  fi
  sleep 5
done

echo "Deployment health check failed: ${PAYLINK_IMAGE}" >&2
"${compose[@]}" ps -a >&2
"${compose[@]}" logs --tail=100 >&2
exit 1
