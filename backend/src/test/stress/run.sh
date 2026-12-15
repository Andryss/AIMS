#!/usr/bin/env bash
set -eu
cd -- "$(dirname -- "$0")"
base_url=${1:?Укажите URL тестового стенда}
shift
output="$PWD/../../../target/stress/$(date -u +%Y%m%dT%H%M%SZ)-$$"
mkdir -p "$output"

jmeter_exit=0
jmeter -n -t stress.jmx -q ../scripts/jmeter/stress.properties "$@" \
  "-Jstress.base_url=$base_url" "-Jstress.output=$output" -j "$output/jmeter.log" || jmeter_exit=$?

printf '%s\n' "$jmeter_exit" > "$output/jmeter.exit"
python3 -B ../scripts/jmeter/report.py "$output" --type stress
