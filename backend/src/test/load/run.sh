#!/usr/bin/env bash
set -eu
cd -- "$(dirname -- "$0")"
base_url=${1:?Укажите URL тестового стенда}
shift
output="$PWD/../../../target/load/$(date -u +%Y%m%dT%H%M%SZ)-$$"
mkdir -p "$output"

jmeter_exit=0
jmeter -n -t load.jmx -q ../scripts/jmeter/load.properties "$@" \
  "-Jload.base_url=$base_url" "-Jload.output=$output" -j "$output/jmeter.log" || jmeter_exit=$?

printf '%s\n' "$jmeter_exit" > "$output/jmeter.exit"
python3 -B ../scripts/jmeter/report.py "$output" --type load
