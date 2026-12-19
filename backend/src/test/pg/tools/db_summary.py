"""Prepare DB-specific blocks and export the saved Allure report to PDF."""

import argparse
import json
import sys
from collections import Counter, defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "scripts"))
from summary.generate import generate, read_allure


OPERATIONS = {
    "schema": "Структура",
    "insert": "Добавление",
    "update": "Изменение",
    "delete": "Удаление",
}


def build_summary(cases, environment, table_count):
    features = defaultdict(Counter)
    by_table = defaultdict(Counter)
    operations = Counter()
    for case in cases:
        labels = {item["name"]: item["value"] for item in case["labels"]}
        features[labels.get("feature", "Прочие")][case["status"]] += 1
        if case["status"] not in ("passed", "failed"):
            continue
        params = {item["name"]: item["value"] for item in case["parameters"]}
        # A foreign-key scenario may mention multiple objects. Its directory
        # identifies the one table for which the scenario was written.
        path = Path(params["sql_file"].strip("'"))
        prefix = path.stem.split("_", 1)[0]
        operation = prefix if prefix in OPERATIONS else "schema"
        by_table[path.parent.name][operation] += 1
        operations[operation] += 1

    sections = []
    count = int(environment.get("Database.tables", table_count or 0))
    if count:
        sections.append({
            "type": "progress", "title": "Покрытие", "unit": "таблиц",
            "value": len(by_table), "total": count,
        })
    else:
        sections.append({
            "type": "metrics", "title": "Покрытие",
            "items": [{"title": "Проверено таблиц", "value": len(by_table)}],
        })
    sections.append({
        "type": "table",
        "title": "Результаты по функциональностям",
        "columns": ["Функциональность", "Всего сценариев", "Пройдено"],
        "rows": [[name, sum(statuses.values()), statuses["passed"]] for name, statuses in sorted(features.items())],
    })
    if operations:
        sections.append({
            "type": "chart", "chart": "bar", "title": "Выполненные типы проверок",
            "data": {OPERATIONS[key]: value for key, value in operations.most_common()},
        })
        sections.append({
            "type": "table", "title": "Выполненные сценарии по таблицам",
            "columns": ["Таблица", *OPERATIONS.values()],
            "rows": [
                [name] + [counts[key] for key in OPERATIONS]
                for name, counts in sorted(by_table.items())
            ],
        })
    return {"title": "Тестирование базы данных", "runId": environment.get("Run.id"), "sections": sections}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Каталог прогона с report/index.html")
    parser.add_argument("--table-count", type=int, help="Число таблиц приложения для старых прогонов")
    args = parser.parse_args()
    report = args.output / "report/index.html"
    widgets, env, cases = read_allure(report)
    if len(cases) != widgets["summary"]["statistic"]["total"]:
        raise ValueError("Число сценариев БД расходится с итогами Allure")
    summary = args.output / "summary/summary.json"
    summary.parent.mkdir(parents=True, exist_ok=True)
    blocks = build_summary(cases, env, args.table_count)
    summary.write_text(json.dumps(blocks, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    generate(widgets, env, summary, report.with_name("summary.pdf"))
