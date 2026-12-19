#!/usr/bin/env bash
set -eu
cd -- "$(dirname -- "$0")"

output="$PWD/../../../target/performance/$(date -u +%Y%m%dT%H%M%SZ)-$$"
mkdir -p "$output"
grep -E '^perf\..+\.limit_ms=' ../scripts/jmeter/performance.properties > "$output/limits.properties"

jmeter_exit=0
jmeter -n -t performance.jmx -q ../scripts/jmeter/performance.properties \
  "-Jperf.base_url=$1" "-Jperf.output=$output" -j "$output/jmeter.log" || jmeter_exit=$?

printf '%s\n' "$jmeter_exit" > "$output/jmeter.exit"
python3 -B ../scripts/jmeter/report.py "$output" --type performance
