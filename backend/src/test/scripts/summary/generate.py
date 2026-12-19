"""Build a PDF from an Allure 2 single-file report and optional summary blocks."""

import argparse
import base64
import json
import re
from collections import Counter, defaultdict
from datetime import datetime
from pathlib import Path
from zoneinfo import ZoneInfo

from .pdf import render


def read_allure(path):
    # Allure 2 embeds each JSON resource in index.html as d('path','base64').
    # Only decode the report data we need, never execute the embedded scripts.
    resources = re.finditer(
        r"d\('(widgets/(?:summary|environment)|data/test-cases/[^']+)\.json','([^']+)'\)",
        path.read_text(encoding="utf-8"),
    )
    widgets = {}
    cases = []
    for match in resources:
        key, payload = match.groups()
        item = json.loads(base64.b64decode(payload, validate=True))
        if key.startswith("widgets/"):
            widgets[key.removeprefix("widgets/")] = item
        elif not item.get("hidden") and not item.get("retry"):
            cases.append(item)
    if "summary" not in widgets:
        raise ValueError(f"{path}: не найдена сводка одностраничного отчёта Allure 2")
    environment = {entry["name"]: entry["values"][0] for entry in widgets.get("environment", [])
                   if entry.get("values")}
    return widgets, environment, cases


def format_seconds(milliseconds):
    return f"{milliseconds / 1000:.2f} с".replace(".", ",")


def feature_results(cases, total_label="Всего сценариев"):
    features = defaultdict(Counter)
    for case in cases:
        labels = {item["name"]: item["value"] for item in case["labels"]}
        features[labels.get("feature", "Прочие")][case["status"]] += 1
    return {
        "type": "table",
        "title": "Результаты по функциональностям",
        "columns": ["Функциональность", total_label, "Пройдено"],
        "rows": [[name, sum(statuses.values()), statuses["passed"]] for name, statuses in sorted(features.items())],
    }


def generate(widgets, env, summary, output):
    data = widgets["summary"]
    extra = json.loads(summary.read_text(encoding="utf-8")) if summary else {}
    if extra.get("runId") and extra["runId"] != env.get("Run.id"):
        raise ValueError("summary.json относится к другому прогону Allure")
    started = datetime.fromtimestamp(data["time"]["start"] / 1000, ZoneInfo("Europe/Moscow"))
    metadata = [started.strftime("%d.%m.%Y   %H:%M МСК")]
    if env.get("Application.version"):
        metadata.append("Версия " + env["Application.version"])
    if env.get("Git.commit"):
        metadata.append("Коммит " + env["Git.commit"][:7])

    counts = data["statistic"]
    items = [
        {"title": "Пройдено", "value": f"{counts['passed']} из {counts['total']}"},
        {"title": "Не пройдено", "value": counts["failed"]},
        {"title": "Сбои", "value": counts["broken"]},
        {"title": "Пропущено", "value": counts["skipped"]},
    ]
    if counts["unknown"]:
        items.append({"title": "Без статуса", "value": counts["unknown"]})
    items.append({"title": "Время тестов", "value": format_seconds(data["time"]["duration"])})
    metrics = extra.get("metrics", {"type": "metrics", "items": items})
    sections = [metrics, *extra.get("sections", [])]
    render(output, extra.get("title") or data["reportName"], metadata, sections,
           summary.parent if summary else output.parent)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("report", type=Path, help="Allure report/index.html")
    parser.add_argument("--summary", type=Path, help="JSON with additional sections")
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    widgets, environment, _ = read_allure(args.report)
    generate(widgets, environment, args.summary, args.output or args.report.with_name("summary.pdf"))
