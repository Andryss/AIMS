"""Build a performance PDF from the saved Allure and aggregate JMeter reports."""

import argparse
import csv
import json
import re
import sys
from collections import Counter, defaultdict
from math import ceil
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parents[1] / "scripts"
sys.path.insert(0, str(SCRIPTS))
from summary.generate import generate, read_allure


PERCENTILES = (50, 90, 95, 99)


def read_limits(run):
    path = run / "limits.properties"
    if not path.exists():
        path = SCRIPTS / "jmeter/performance.properties"
    return {name: int(value) for name, value in re.findall(
        r"^perf\.(.+?)\.limit_ms\s*=\s*(\d+)", path.read_text(encoding="utf-8"), re.MULTILINE
    )}


def number(value):
    return f"{value:,}".replace(",", " ").replace(".", ",")


def measurements(run, operations, statistics):
    limits = read_limits(run)
    durations = defaultdict(list)
    samples = Counter()
    with (run / "measured.jtl").open(encoding="utf-8-sig", newline="") as stream:
        for sample in csv.DictReader(stream, strict=True):
            name, elapsed = sample["label"], int(sample["elapsed"])
            if name not in operations or name not in statistics:
                raise ValueError(f"Операция {name} отсутствует в Allure или сводке JMeter")
            samples[name] += 1
            if sample["success"] == "true":
                durations[name].append(elapsed)
    durations["Total"] = [value for values in durations.values() for value in values]
    samples["Total"] = sum(samples.values())
    rows = []
    for name in [*operations, "Total"]:
        title = "Все операции" if name == "Total" else operations[name]["name"]
        limit = number(limits[name]) if name in limits else "—"
        if name not in statistics:
            rows.append([title, "—", "—", *(["—"] * len(PERCENTILES)), "—", limit])
            continue
        stats = statistics[name]
        # Use the entire successful sample set, not a rolling percentile window.
        values = sorted(durations[name])
        if samples[name] != stats["sampleCount"] or len(values) != stats["sampleCount"] - stats["errorCount"]:
            raise ValueError(f"Число запросов или ошибок {name} расходится с отчётом JMeter")
        percentiles = [
            values[ceil(p * len(values) / 100) - 1] if values else "—" for p in PERCENTILES
        ]
        rows.append([title, number(stats["sampleCount"]), number(round(stats["throughput"], 1)),
                     *percentiles, number(int(stats["maxResTime"])), limit])
    return {
        "type": "table", "title": "Результаты измерений", "repeatTitle": True,
        "columns": ["Операция", "Запросы", "Запр./с", *[f"P{p},\nмс" for p in PERCENTILES],
                    "Макс.,\nмс", "Лимит,\nмс"],
        "widths": [143, 59, 54, 40, 40, 40, 40, 46, 49], "rows": rows, "totalRow": True,
        "highlightColumns": [3, 4, 5, 6],
    }


def graph_data(source, key):
    # Read just the embedded JSON for the existing dashboard chart, never execute JS.
    match = re.search(r"var\s+" + key + r"Infos\s*=\s*\{\s*data:\s*", source)
    if not match:
        raise ValueError(f"В общем отчёте JMeter отсутствует график {key}")
    data, _ = json.JSONDecoder().raw_decode(source, match.end())
    return data["result"]


def charts(run, operations, totals):
    source = (run / "report/content/js/graph.js").read_text(encoding="utf-8")
    codes = graph_data(source, "codesPerSecond")
    origin = codes["minX"]
    duration = (codes["maxX"] - origin) / 1000
    periods = []
    for case in operations.values():
        start = max(0, (case["time"]["start"] - origin) / 1000)
        stop = min(duration, (case["time"]["stop"] - origin) / 1000)
        story = next((p["value"] for p in case["labels"] if p["name"] == "story"), case["name"])
        if stop > start:
            periods.append([start if periods else 0, stop, story])

    def timeline(graph, title, labels):
        data = {s["label"]: s["data"] for s in graph["series"]}
        series = [{"label": label, "data": [[(t - origin) / 1000, v] for t, v in sorted(data[key])]}
                  for key, label in labels.items() if data.get(key)]
        if not series:
            raise ValueError(f"Нет данных JMeter для графика «{title}»")
        return {"type": "chart", "chart": "time_series", "title": title, "series": series,
                "duration": duration, "interval": graph["granularity"] / 1000, "periods": periods}

    if totals["sampleCount"] > totals["errorCount"]:
        yield timeline(graph_data(source, "responseTimePercentilesOverTime"),
                       "Время ответа на успешные запросы, мс",
                       {"99th percentile": "P99", "95th percentile": "P95"})
    yield timeline(codes, "Ответы в секунду по HTTP-кодам",
                   {s["label"]: "HTTP " + s["label"] for s in codes["series"]})


def main(output):
    run = output.parent
    widgets, env, cases = read_allure(output / "report/index.html")
    operations = {case["fullName"].removeprefix("performance."): case
                  for case in sorted(cases, key=lambda case: case["time"]["start"])}
    if len(operations) != widgets["summary"]["statistic"]["total"]:
        raise ValueError("Число операций расходится с итогами Allure")
    statistics = json.loads((run / "report/statistics.json").read_text(encoding="utf-8"))
    blocks = {
        "title": "Тестирование производительности",
        "runId": env.get("Run.id"),
        "sections": [measurements(run, operations, statistics), *charts(run, operations, statistics["Total"])],
    }
    summary = output / "summary/summary.json"
    summary.parent.mkdir(parents=True, exist_ok=True)
    summary.write_text(json.dumps(blocks, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    generate(widgets, env, summary, output / "report/summary.pdf")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Каталог allure-data прогона JMeter")
    main(parser.parse_args().output.resolve())
