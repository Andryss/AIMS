#!/usr/bin/env bash
set -eu
python="$(cd -- "$(dirname -- "$0")/../../.." && pwd)/.venv/bin/python"
[ -x "$python" ] || python=python3

if [ "${1:-}" = report ]; then
  shift
  exec "$python" -B "$(dirname -- "$0")/report.py" "$@"
fi

cd -- "$(dirname -- "$0")"
base_url=${1:?Укажите URL тестового стенда}
shift
if [[ "$base_url" == *[@?#]* || "$*" == *-Jvolume.*auth_body=* || "$*" == *-Jvolume.base_url=* ]]; then
  echo 'URL задавайте без учётных данных и query; логин и пароль — в volume.properties.' >&2
  exit 2
fi
output="$PWD/../../../target/volume/$(date -u +%Y%m%dT%H%M%SZ)-$$"
mkdir -p "$output"
printf 'Results: %s\n' "$output"

jmeter_exit=0
jmeter -n -t volume.jmx -q volume.properties "$@" \
  "-Jvolume.base_url=$base_url" "-Jvolume.output=$output" -j "$output/jmeter.log" || jmeter_exit=$?

printf '%s\n' "$jmeter_exit" > "$output/jmeter.exit"
"$python" -B report.py "$output"
