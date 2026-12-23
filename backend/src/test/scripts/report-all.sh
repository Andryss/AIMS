#!/usr/bin/env bash
set -euo pipefail

scripts_dir=$(cd "$(dirname "$0")" && pwd)
backend_dir=$(cd "$scripts_dir/../../.." && pwd)
results_root="$backend_dir/target/custom-tests"
output="$results_root/all-tests"

if compgen -G "$results_root/*/results/*-result.json" > /dev/null; then
    mkdir -p "$output/history" "$output/results"
    rm -rf "$output/results/history"
    cp -R "$output/history" "$output/results/history"
    allure generate "$results_root"/*/results --clean --lang ru \
        --name "Сводный отчёт о тестировании" -o "$output/report"
    cp -R "$output/report/history/." "$output/history/"
    allure generate "$results_root"/*/results --clean --single-file --lang ru \
        --name "Сводный отчёт о тестировании" -o "$output/report"
    rm -rf "$output/report/history" "$output/report/export" "$output/report/summary.json"
fi

if compgen -G "$results_root/*-test/report/summary.pdf" > /dev/null; then
    python3 -B "$scripts_dir/merge_reports.py" "$results_root"
fi
