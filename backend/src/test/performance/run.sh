#!/usr/bin/env bash
set -eu
performance="$(cd -- "$(dirname -- "$0")" && pwd)"
backend="$(cd -- "$performance/../../.." && pwd)"
python="$backend/.venv/bin/python"
[ -x "$python" ] || python=python3

scenarios() {
  sed -n 's/.*<ThreadGroup .*testname="\([^"]*\)" enabled="true".*/\1/p' "$performance/performance.jmx"
}

case "${1:-}" in
  list) scenarios; exit ;;
  report) shift; exec "$python" -B "$performance/scripts/merge_results.py" "$@" ;;
esac

base_url=${1:?Укажите URL тестового стенда}
shift
[ "${1:-all}" != all ] || set -- $(scenarios)

cd -- "$performance"
mkdir -p "$backend/target/performance"
output=$(mktemp -d "$backend/target/performance/$(date -u +%Y%m%dT%H%M%SZ)-XXXXXX")
printf 'Results: %s\n' "$output"
cp performance.jmx "$output/plan.jmx"
cp ../scripts/jmeter/performance.properties "$output/performance.properties"
printf '\nperf.base_url=%s\nperf.fixture_path=%s\n' "$base_url" "$performance/fixtures/evidence.jpg" >> "$output/performance.properties"
grep -E '^perf\..+\.limit_ms=' "$output/performance.properties" > "$output/limits.properties"

for scenario in "$@"; do
  scenario_output="$output/scenarios/$scenario"
  mkdir -p "$scenario_output"
  cp "$output/performance.properties" "$output/limits.properties" "$scenario_output/"
  printf '\nperf.scenarios=%s\nperf.output=%s\n' "$scenario" "$scenario_output" >> "$scenario_output/performance.properties"
  printf '\nScenario: %s\n' "$scenario"

  jmeter_exit=0
  jmeter -n -t "$output/plan.jmx" -q "$scenario_output/performance.properties" \
    -j "$scenario_output/jmeter.log" || jmeter_exit=$?
  printf '%s\n' "$jmeter_exit" > "$scenario_output/jmeter.exit"
done

exec "$python" -B "$performance/scripts/merge_results.py" "$output"
