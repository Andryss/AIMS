#!/usr/bin/env bash
set -euo pipefail

psql -X -v ON_ERROR_STOP=1 -f support/setup.sql \
  2>&1 | tee /output/results/logs/setup.log

status=0
python -m pytest -q -p no:cacheprovider tools/test_database.py --alluredir=/output/results || status=$?
bash /work/scripts/report.sh /output
python tools/db_summary.py /output

exit "$status"
