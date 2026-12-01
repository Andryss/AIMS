#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/../../../.."
report_dir="backend/target/custom-tests/semgrep-test/report"
mkdir -p "$report_dir"

exec semgrep scan \
    --config p/java \
    --config p/secrets \
    --config p/security-audit \
    --config p/owasp-top-ten \
    --config p/cwe-top-25 \
    --config p/default \
    --config p/r2c-security-audit \
    --config p/secure-defaults \
    --error --strict --metrics=off \
    --json-output "$report_dir/semgrep.json" \
    --sarif-output "$report_dir/semgrep.sarif" \
    backend/src/main/java
