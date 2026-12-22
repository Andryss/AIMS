"""Build a performance PDF from the saved Allure and JMeter dashboards."""

import argparse
import csv
import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parents[1] / "scripts"
sys.path.insert(0, str(SCRIPTS))
from jmeter.summary_data import PERCENTILES, graph_data, number, operation_directory, percentiles, response_times, timeline
from summary.generate import generate, read_allure


def read_limits(run):
    path = run / "limits.properties"
    if not path.exists():
        path = SCRIPTS / "jmeter/performance.properties"
    return {name: int(value) for name, value in re.findall(
        r"^perf\.(.+?)\.limit_ms\s*=\s*(\d+)", path.read_text(encoding="utf-8"), re.MULTILINE
    )}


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
        values = durations[name]
        if samples[name] != stats["sampleCount"] or len(values) != stats["sampleCount"] - stats["errorCount"]:
            raise ValueError(f"Число запросов или ошибок {name} расходится с отчётом JMeter")
        rows.append([title, number(stats["sampleCount"]), number(round(stats["throughput"], 1)),
                     *percentiles(values), number(int(stats["maxResTime"])), limit])
    return {
        "type": "table", "title": "Результаты измерений", "repeatTitle": True,
        "columns": ["Операция", "Выполнения", "Опер./с", *[f"P{p},\nмс" for p in PERCENTILES],
                    "Макс.,\nмс", "Лимит,\nмс"],
        "widths": [143, 63, 50, 40, 40, 40, 40, 46, 49], "rows": rows, "totalRow": True,
        "highlightColumns": [3, 4, 5, 6],
    }


def charts(run, operations, statistics):
    for name, case in operations.items():
        response = {"title": "Время ответа на успешные запросы, мс", "text": "Нет успешных ответов"}
        throughput = {"title": "Ответы в секунду по HTTP-кодам", "text": "Нет измерений"}
        if name in statistics:
            source = (run / "operations" / operation_directory(name) / "report/content/js/graph.js").read_text(encoding="utf-8")
            codes = graph_data(source, "codesPerSecond")
            if statistics[name]["sampleCount"] > statistics[name]["errorCount"]:
                response = response_times(source, codes)
            throughput = timeline(codes, throughput["title"],
                                  {"HTTP " + s["label"]: s["data"] for s in codes["series"]})
        else:
            response["text"] = "Нет измерений"
        yield {"type": "chart_row", "title": case["name"], "height": 110,
               "charts": [response, throughput]}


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
        "sections": [measurements(run, operations, statistics), *charts(run, operations, statistics)],
    }
    summary = output / "summary/summary.json"
    summary.parent.mkdir(parents=True, exist_ok=True)
    summary.write_text(json.dumps(blocks, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    generate(widgets, env, summary, output / "report/summary.pdf")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Каталог allure-data прогона JMeter")
    main(parser.parse_args().output.resolve())
