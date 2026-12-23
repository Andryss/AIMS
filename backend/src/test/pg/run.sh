#!/usr/bin/env bash
set -euo pipefail

CONTAINER_ENGINE="${CONTAINER_ENGINE:-docker}"

cd "$(dirname "$0")"

TEST_UID=$(id -u)
TEST_GID=$(id -g)
TEST_COMMIT=$(git rev-parse HEAD)
COMPOSE_PROJECT_NAME=aims-db-tests-$$
export TEST_UID TEST_GID TEST_COMMIT COMPOSE_PROJECT_NAME

output="$(cd ../../.. && pwd)/target/custom-tests/db-test"
mkdir -p "$output"
mkdir "$output/.run.lock"
cleanup() {
  local exit_status=$?
  "$CONTAINER_ENGINE" compose down --volumes --remove-orphans || exit_status=$?
  rmdir "$output/.run.lock"
  if [[ -f "$output/report/index.html" ]]; then
    echo "Allure HTML: $output/report/index.html"
  fi
  if [[ -f "$output/report/summary.pdf" ]]; then
    echo "PDF: $output/report/summary.pdf"
  fi
  exit "$exit_status"
}
trap cleanup EXIT

rm -rf "$output/results" "$output/report" "$output/summary"
mkdir -p "$output/results/logs" "$output/history"

"$CONTAINER_ENGINE" compose build
"$CONTAINER_ENGINE" compose up -d --wait --wait-timeout 60 db
"$CONTAINER_ENGINE" compose run --rm migrations 2>&1 | tee "$output/results/logs/migrations.log"
"$CONTAINER_ENGINE" compose run --rm tests
