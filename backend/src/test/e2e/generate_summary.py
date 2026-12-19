"""Export the business-cycle Allure report with use-case and browser coverage."""

import argparse
import json
import re
import subprocess
import sys
from collections import Counter, defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
from summary.generate import feature_results, generate, read_allure


ROOT = Path(__file__).resolve().parents[4]
CATALOG = "docs/use-case/README.md"


def read_catalog(revision):
    # Rebuilding an archived report must use the catalog from the tested revision.
    if revision:
        if not re.fullmatch(r"[0-9a-f]{7,40}", revision):
            raise ValueError(f"Некорректный коммит Allure: {revision}")
        source = subprocess.check_output(
            ["git", "show", f"{revision}:{CATALOG}"], cwd=ROOT, encoding="utf-8"
        )
    else:
        source = (ROOT / CATALOG).read_text(encoding="utf-8")
    entries = re.findall(r"^\|\s*(UC\d+)\s*\|\s*\[([^\]]+)\]", source, re.MULTILINE)
    catalog = dict(entries)
    if not catalog or len(catalog) != len(entries):
        raise ValueError(f"Проверьте список прецедентов в {CATALOG}")
    return catalog


def use_case_id(case):
    suites = [label["value"] for label in case["labels"] if label["name"] == "suite"]
    for title in [*suites, case["name"]]:
        match = re.match(r"(UC\d+)\b", title)
        if match:
            return match.group(1)
    return None


def build_sections(cases, catalog):
    covered = set()
    results = defaultdict(lambda: defaultdict(Counter))
    durations = Counter()
    browsers = set()
    for case in cases:
        identifier = use_case_id(case)
        if identifier in catalog and case["status"] in ("passed", "failed"):
            covered.add(identifier)

        params = {p["name"]: p["value"] for p in case.get("parameters", [])}
        browser = params.get("Браузер", "Не указан").split(" (", 1)[0]
        browsers.add(browser)
        results[identifier][browser][case["status"]] += 1
        if case["status"] != "skipped" and "duration" in case.get("time", {}):
            durations[browser] += case["time"]["duration"]

    sections = [
        {"type": "progress", "title": "Покрытие прецедентов использования",
         "value": len(covered), "total": len(catalog)},
        feature_results(cases, total_label="Всего запусков"),
    ]
    browsers = sorted(browsers)
    rows = []
    for identifier, by_browser in sorted(results.items(), key=lambda item: int(item[0][2:]) if item[0] else 0):
        title = identifier or "Без привязки"
        if identifier in catalog:
            title = f"{identifier}. {catalog[identifier]}"
        row = [title]
        for browser in browsers:
            counts = by_browser[browser]
            row.append(f"{counts['passed']} из {counts.total()}" if counts else "—")
        rows.append(row)
    if rows:
        sections.append({
            "type": "table", "title": "Пройденные проверки по прецедентам и браузерам",
            "columns": ["Прецедент", *browsers], "rows": rows,
            "widths": [3] + [1] * len(browsers),
        })
    if durations:
        sections.append({
            "type": "chart", "chart": "bar", "title": "Время выполнения тестов по браузерам",
            "unit": " с", "data": {name: round(ms / 1000, 2) for name, ms in sorted(durations.items())},
        })
    return sections


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Каталог прогона с report/index.html")
    output = parser.parse_args().output
    widgets, env, cases = read_allure(output / "report/index.html")
    if len(cases) != widgets["summary"]["statistic"]["total"]:
        raise ValueError("Число проверок бизнес-цикла расходится с итогами Allure")
    catalog = read_catalog(env.get("Git.commit"))
    blocks = {
        "title": "Тестирование бизнес-цикла",
        "runId": env.get("Run.id"),
        "sections": build_sections(cases, catalog),
    }
    summary = output / "summary/summary.json"
    summary.parent.mkdir(parents=True, exist_ok=True)
    summary.write_text(json.dumps(blocks, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    generate(widgets, env, summary, output / "report/summary.pdf")
