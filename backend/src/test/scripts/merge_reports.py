"""Объединить готовые PDF в порядке разделов 5.2 тест-плана."""

import sys
from pathlib import Path

from pypdf import PdfWriter


ORDER = (
    "db-test", "functional-test", "e2e-test", "e2e-interface-test",
    "performance-test", "load-test", "stress-test", "volume-test",
    "security-test", "semgrep-test", "failover-test", "configuration-test", "installation-test",
)


def merge(root):
    reports = {path.parents[1].name: path for path in root.glob("*-test/report/summary.pdf") if path.is_file()}
    if not reports:
        return

    writer = PdfWriter()
    for name in (*ORDER, *sorted(reports.keys() - set(ORDER))):
        if name in reports:
            writer.append(reports[name], import_outline=False)

    output = root / "all-tests/report/summary.pdf"
    output.parent.mkdir(parents=True, exist_ok=True)
    writer.write(output)
    print(f"Объединено отчётов: {len(reports)}. {output}")


if __name__ == "__main__":
    merge(Path(sys.argv[1]))
