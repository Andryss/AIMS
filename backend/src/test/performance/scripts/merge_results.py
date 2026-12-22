"""Collect scenario results or combine saved runs, then generate their shared report."""

import csv
import heapq
import json
import subprocess
import sys
import xml.etree.ElementTree as ET
from contextlib import ExitStack
from datetime import datetime, timezone
from pathlib import Path
from tempfile import mkdtemp

BACKEND = Path(__file__).resolve().parents[4]


def merge(sources, run):
    limits = [(source / "limits.properties").read_bytes() for source in sources]
    if any(value != limits[0] for value in limits):
        raise ValueError("Лимиты времени ответа различаются; формируйте отчёты этих запусков отдельно.")
    (run / "limits.properties").write_bytes(limits[0])
    (run / "sources.json").write_text(json.dumps([str(p) for p in sources], indent=2) + "\n")
    for filename in ("raw.jtl", "measured.jtl", "verification.jtl"):
        with ExitStack() as stack, (run / filename).open("w", newline="") as output:
            streams = [stack.enter_context((source / filename).open(newline="", encoding="utf-8-sig"))
                       for source in sources]
            headers = [stream.readline() for stream in streams]
            if not headers[0] or any(header != headers[0] for header in headers):
                raise ValueError(f"Различаются заголовки {filename}.")
            output.write(headers[0])  # Preserve JMeter's quoted custom-variable names.
            columns = next(csv.reader([headers[0]]))
            readers = [csv.DictReader(stream, fieldnames=columns) for stream in streams]
            rows = heapq.merge(*readers, key=lambda row: int(row["timeStamp"]))
            csv.DictWriter(output, columns).writerows(rows)
    errors = ET.Element("testResults", version="1.2")
    for source in sources:
        if (source / "errors.xml").exists():
            errors.extend(ET.parse(source / "errors.xml").getroot())
    ET.ElementTree(errors).write(run / "errors.xml", encoding="utf-8", xml_declaration=True)
    code = next((int((source / "jmeter.exit").read_text()) for source in sources
                 if int((source / "jmeter.exit").read_text()) != 0), 0)
    (run / "jmeter.exit").write_text(str(code) + "\n")


if __name__ == "__main__":
    sources = [Path(path).resolve() for path in sys.argv[1:]]
    if not sources or len(set(sources)) != len(sources):
        raise ValueError("Укажите один или несколько разных каталогов запусков.")
    if len(sources) == 1:
        run = sources[0]
        scenarios = run / "scenarios"
        if scenarios.is_dir():
            merge(sorted(path for path in scenarios.iterdir() if path.is_dir()), run)
    else:
        run = Path(mkdtemp(prefix=datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ-merged-"),
                           dir=BACKEND / "target/performance"))
        merge(sources, run)
    print("Results:", run, flush=True)
    sys.exit(subprocess.run([sys.executable, "-B", str(BACKEND / "src/test/scripts/jmeter/report.py"),
                             str(run), "--type", "performance"], cwd=BACKEND).returncode)
