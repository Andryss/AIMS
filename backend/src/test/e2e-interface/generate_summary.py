"""Export an interface test summary from a single-file Allure report."""

import argparse
import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
from summary.generate import generate, read_allure


# Directly observable form and error handling requirements, independent of the selected tests.
REQUIREMENTS = {
    "3.2.2": "Подсказки при заполнении форм",
    "3.2.3": "Запрет сохранения некорректных данных",
    "3.2.4": "Указание полей с ошибками",
    "3.3.2": "Понятное сообщение при недоступности сервера",
}
STATUSES = {
    "passed": "Пройдено",
    "failed": "Не пройдено",
    "broken": "Сбой",
    "skipped": "Пропущено",
    "unknown": "Без статуса",
}
SRS = re.compile(r"^SRS\s+(\d+(?:\.\d+)+)\b")


def requirement_id(suite, name):
    for title in (suite, name):
        match = SRS.match(title)
        if match:
            return match.group(1)
    return None


def outcome(counts):
    if not counts:
        return "—"
    if len(counts) == 1:
        return STATUSES[next(iter(counts))]
    return "\n".join(f"{label} ({counts[status]})" for status, label in STATUSES.items() if counts[status])


def build_sections(cases, env):
    browsers = [name.strip() for name in env.get("Browsers", "").split(",") if name.strip()]
    requirements = REQUIREMENTS.copy()
    results = defaultdict(Counter)
    covered = set()
    scenarios = set()
    for case in cases:
        labels = {item["name"]: item["value"] for item in case["labels"]}
        identifier = requirement_id(labels.get("suite", ""), case["name"])
        requirements.setdefault(identifier, "Вне перечня")
        params = {p["name"]: p["value"] for p in case.get("parameters", [])}
        browser = params.get("Браузер", "Не указан").split(" (", 1)[0]
        if browser not in browsers:
            browsers.append(browser)
        status = case["status"]
        results[identifier, browser][status] += 1
        if status in ("passed", "failed") and identifier in REQUIREMENTS:
            covered.add(identifier)
        title = SRS.sub("", case["name"]).lstrip(". ").removesuffix(f" — {browser}")
        scenarios.add((identifier or "—", labels.get("story", "—"), title))

    rows = []
    for identifier, label in requirements.items():
        row = [identifier or "—", label]
        row.extend(outcome(results[identifier, browser]) for browser in browsers)
        rows.append(row)

    sections = [
        {"type": "progress", "title": "Покрытие требований к интерфейсу",
         "value": len(covered), "total": len(REQUIREMENTS)},
        {"type": "table", "title": "Результаты по требованиям и браузерам",
         "columns": ["SRS", "Требование", *browsers], "rows": rows,
         "widths": [0.65, 2.5] + [1] * len(browsers)},
    ]
    if scenarios:
        sections.append({"type": "table", "title": "Сценарии прогона",
                         "columns": ["SRS", "Сценарий", "Что проверяли"],
                         "rows": sorted(scenarios), "widths": [0.65, 2, 3.5]})
    return sections


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Каталог прогона с report/index.html")
    output = parser.parse_args().output
    widgets, env, cases = read_allure(output / "report/index.html")
    if len(cases) != widgets["summary"]["statistic"]["total"]:
        raise ValueError("Число проверок интерфейса расходится с итогами Allure")
    blocks = {
        "title": "Тестирование интерфейса",
        "runId": env.get("Run.id"),
        "sections": build_sections(cases, env),
    }
    summary = output / "summary/summary.json"
    summary.parent.mkdir(parents=True, exist_ok=True)
    summary.write_text(json.dumps(blocks, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    generate(widgets, env, summary, output / "report/summary.pdf")
