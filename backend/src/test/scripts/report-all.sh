#!/usr/bin/env bash
set -euo pipefail

scripts_dir=$(cd "$(dirname "$0")" && pwd)
results_root="$scripts_dir/../../../target/custom-tests"
output="$results_root/all-tests"

mkdir -p "$output/history"
allure generate "$results_root"/*/results "$output" --clean --single-file --lang ru \
    --name "Сводный отчёт о тестировании" -o "$output/report"
cp -R "$output/report/history/." "$output/history/"
rm -rf "$output/report/history" "$output/report/export" "$output/report/summary.json"
