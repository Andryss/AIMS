"""Generate a volume-test PDF from saved JMeter measurements and Allure."""

import argparse
import json
import sys
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
from jmeter.summary_data import number
from summary.generate import generate, read_allure
from volume_data import ACTIONS, MAX_BYTES_PER_INCIDENT, volume_summary


SCENARIOS = {"minimal": "Минимальный", "light": "Лёгкий", "medium": "Средний",
             "heavy": "Тяжёлый", "full": "Полный"}
UNITS = ("Б", "КБ", "МБ", "ГБ", "ТБ")
RELATED_ENTITIES = (
    ("Инопланетяне", ("create-alien",)),
    ("Оборудование", ("create-equipment", "receive-tender")),
    ("Заявки оборудования", ("create-equipment-movement", "create-equipment-return")),
    ("Тендеры", ("create-tender",)),
    ("Заявки на задержание", ("create-detention-request",)),
    ("Отчёты прикрытия", ("create-incident-cleanup-report",)),
)


def unit_for(value):
    # The plan's 80 MB limit is exactly 80,000,000 bytes.
    return next((i for i in range(len(UNITS) - 1) if abs(value) < 1000 ** (i + 1)), len(UNITS) - 1)


def decimal(value):
    return f"{value:.2f}".rstrip("0").rstrip(".").replace(".", ",")


def size(value):
    power = unit_for(value)
    return f"{decimal(value / 1000 ** power)} {UNITS[power]}"


def scenario_table(scenarios):
    def row(title, values):
        files = "—" if values["missing_sizes"] else size(values["file_bytes"])
        return [title, *[number(values[key]) for key in ACTIONS], files]

    order = [*SCENARIOS, *sorted(scenarios.keys() - SCENARIOS.keys())]
    rows = [row(SCENARIOS.get(key, key), scenarios[key]) for key in order if key in scenarios]
    rows.append(row("Всего", sum(scenarios.values(), Counter())))
    return {
        "type": "table", "title": "Результаты по сценариям", "repeatTitle": True,
        "columns": ["Сценарий", "Создано\nинцидентов", "Завершено\nсценариев", "Обновления",
                    "Загружено\nфайлов", "Скачано\nфайлов", "Объём\nфайлов"],
        "widths": [91, 73, 71, 74, 69, 61, 72], "cellPadding": 4, "verticalPadding": 4,
        "rows": rows, "totalRow": True,
    }


def growth_table(summary):
    first = summary["snapshots"][0]
    total = summary["delta"]["total_bytes"]
    rows = []
    for name, key in (("База данных", "database_bytes"), ("Файлы", "storage_bytes"), ("Всего", "total_bytes")):
        growth = summary["delta"][key]
        before = first[key] if key != "total_bytes" else first["database_bytes"] + first["storage_bytes"]
        share = f"{decimal(100 * growth / total)} %" if total > 0 and min(summary["delta"].values()) >= 0 else "—"
        average = size(growth / summary["created"]) if summary["bytes_per_incident"] is not None else "—"
        rows.append([name, size(before), size(before + growth), size(growth), share, average])
    return {
        "type": "table", "title": "Изменение объёма данных",
        "columns": ["Хранилище", "До теста", "После теста", "Прирост", "Доля прироста", "На инцидент"],
        "rows": rows, "widths": [92, 83, 84, 80, 90, 82], "totalRow": True,
        "verticalPadding": 4, "cellPadding": 4,
    }


def related_records_table(scenarios):
    def row(title, values):
        return [title, *[number(sum(values[label] for label in labels)) for _, labels in RELATED_ENTITIES]]

    order = [*SCENARIOS, *sorted(scenarios.keys() - SCENARIOS.keys())]
    return {"type": "table", "title": "Созданные связанные записи", "repeatTitle": True,
            "columns": ["Сценарий", *[name for name, _ in RELATED_ENTITIES]],
            "rows": [*[row(SCENARIOS.get(key, key), scenarios[key]) for key in order if key in scenarios],
                     row("Всего", sum(scenarios.values(), Counter()))],
            "totalRow": True, "cellPadding": 4, "verticalPadding": 4}


def growth_chart(snapshots, name, key):
    # Older plans report database-wide incident counts. Current plans count from zero.
    first = snapshots[0]
    points = {p["incidents"] - first["incidents"]: p[key] - first[key] for p in snapshots}
    power = unit_for(max(map(abs, points.values())))
    return {"type": "chart", "chart": "line", "title": f"{name}, {UNITS[power]}",
            "xLabel": "Создано инцидентов",
            "data": [[n, value / 1000 ** power] for n, value in sorted(points.items())]}


def sections(summary):
    cost = summary["bytes_per_incident"]
    if cost is None:
        stopped = any(issue.startswith("check-disk-limit:") for issue in summary["issues"])
        reason = "Достигнут порог заполнения диска." if stopped else "Прогон неполный или содержит ошибки."
        yield {"type": "text", "text": f"{reason} Средний расход на инцидент не рассчитан."}
    elif 0 <= cost <= MAX_BYTES_PER_INCIDENT:
        yield {"type": "progress", "title": "Средний расход на инцидент", "value": cost,
               "total": MAX_BYTES_PER_INCIDENT, "amount": f"{size(cost)} из {size(MAX_BYTES_PER_INCIDENT)}"}
    else:
        verdict = "Лимит превышен." if cost > MAX_BYTES_PER_INCIDENT else "Общий объём данных уменьшился."
        yield {"type": "text", "text": f"{verdict} Среднее изменение объёма на инцидент {size(cost)} "
                                       f"при лимите {size(MAX_BYTES_PER_INCIDENT)}."}

    snapshots = summary["snapshots"]
    if summary["delta"] and snapshots[0]["phase"] == "baseline" and snapshots[-1]["phase"] == "final":
        yield growth_table(summary)
        if snapshots[-1]["incidents"] > snapshots[0]["incidents"]:
            yield {"type": "chart_row", "height": 90, "charts": [
                growth_chart(snapshots, "Прирост базы данных", "database_bytes"),
                growth_chart(snapshots, "Прирост объёма файлов", "storage_bytes"),
            ]}
    if summary["scenarios"]:
        yield scenario_table(summary["scenarios"])
        if any(values[label] for values in summary["scenarios"].values()
               for _, labels in RELATED_ENTITIES for label in labels):
            yield related_records_table(summary["scenarios"])


def generate_pdf(output, summary):
    widgets, env, _ = read_allure(output / "report/index.html")
    blocks = {"title": "Объёмное тестирование", "runId": env.get("Run.id"), "sections": list(sections(summary))}
    path = output / "summary/summary.json"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(blocks, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    generate(widgets, env, path, output / "report/summary.pdf")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Каталог allure-data прогона JMeter")
    output = parser.parse_args().output.resolve()
    generate_pdf(output, volume_summary(output.parent))
