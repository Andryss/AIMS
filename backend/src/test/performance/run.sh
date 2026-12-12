#!/usr/bin/env bash
set -eu
cd -- "$(dirname -- "$0")"

output="$PWD/../../../target/performance/$(date -u +%Y%m%dT%H%M%SZ)-$$"
mkdir -p "$output"

jmeter_exit=0
jmeter -n -t performance.jmx -q config/performance.properties \
  "-Jperf.base_url=$1" "-Jperf.output=$output" -j "$output/jmeter.log" || jmeter_exit=$?

printf '%s\n' "$jmeter_exit" > "$output/jmeter.exit"
python3 -B scripts/reporting.py "$output"
