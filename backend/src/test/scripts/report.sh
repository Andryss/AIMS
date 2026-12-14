#!/usr/bin/env bash
set -euo pipefail

output=${1:?Укажите каталог результатов прогона}

if ! compgen -G "$output/results/*-result.json" > /dev/null; then
    echo "Нет результатов тестов для формирования отчёта: $output/results" >&2
    exit 1
fi

mkdir -p "$output/history"
if [[ ! -d "$output/results/history" ]]; then
    cp -R "$output/history" "$output/results/history"
fi
allure generate "$output/results" --clean --lang ru -o "$output/report"
if [[ -d "$output/report/history" ]]; then
    cp -R "$output/report/history/." "$output/history/"
fi
allure generate "$output/results" --clean --single-file --lang ru -o "$output/report"
rm -rf "$output/report/history" "$output/report/export" "$output/report/summary.json"
