#!/usr/bin/env bash
set -eu
python="$(cd -- "$(dirname -- "$0")/../../.." && pwd)/.venv/bin/python"
[ -x "$python" ] || python=python3

if [ "${1:-}" = report ]; then
  shift
  exec "$python" -B "$(dirname -- "$0")/../scripts/jmeter/report.py" "$@" --type load
fi

cd -- "$(dirname -- "$0")"
base_url=${1:?Укажите URL тестового стенда}
shift
output="$PWD/../../../target/load/$(date -u +%Y%m%dT%H%M%SZ)-$$"
mkdir -p "$output"
printf 'Results: %s\n' "$output"

jmeter_exit=0
jmeter -n -t load.jmx -q ../scripts/jmeter/load.properties "$@" \
  "-Jload.base_url=$base_url" "-Jload.output=$output" -j "$output/jmeter.log" || jmeter_exit=$?

printf '%s\n' "$jmeter_exit" > "$output/jmeter.exit"
"$python" -B ../scripts/jmeter/report.py "$output" --type load
