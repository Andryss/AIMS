"""Build the load test PDF from Allure and JMeter's raw request samples."""

import argparse
import csv
import json
import sys
from collections import Counter, defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
from jmeter.summary_data import PERCENTILES, number, percentiles, timeline
from summary.generate import generate, read_allure


# Contiguous steps in load.jmx. A repeated request is a separate step, not a retry.
ACTIONS = {
    "Просмотр инцидента": "list-incidents get-incident-card",
    "Создание и изменение инцидента": "upload-file create-incident get-incident update-incident get-incident",
    "Изменение уровня угрозы": "set-threat-level get-saved-threat",
    "Добавление комментария": "list-comments-count create-comment get-saved-comment",
    "Просмотр оборудования": "list-equipment",
    "Добавление оборудования": "create-equipment get-saved-equipment",
    "Просмотр тендера": "list-tenders get-tender",
    "Изменение тендера": "update-tender get-saved-tender",
    "Просмотр аналитики": "analytics-incidents analytics-equipment analytics-detention-requests",
    "Просмотр заявки на заключение": "list-detentions get-detention",
    "Изменение заявки на заключение": "update-detention get-saved-detention",
    "Создание отчёта об очистке": "upload-file create-cleanup-report get-saved-cleanup",
    "Просмотр отчёта об очистке": "get-saved-cleanup",
}
SEQUENCES = {tuple(steps.split()): title for title, steps in ACTIONS.items()}
PREFIXES = {seq[:i] for seq in SEQUENCES for i in range(1, len(seq))}


def completed_action(pending, sample, start, end):
    """Match complete actions within one JMeter thread and phase in JTL order."""
    thread, phase = sample["threadName"], sample["phase"]
    step = sample["label"].split("/", 1)[-1]
    success = sample["success"] == "true"
    sequence, began, passed = pending.pop((thread, phase), ((), start, True))
    sequence += (step,)
    if sequence not in PREFIXES and sequence not in SEQUENCES:
        sequence, began, passed = (step,), start, True
    if sequence in PREFIXES:
        pending[thread, phase] = sequence, began, passed and success
    elif sequence in SEQUENCES:
        return SEQUENCES[sequence], end - began, passed and success


def read_samples(run, roles, totals):
    users, active = defaultdict(set), set()
    requests, errors, actions = Counter(), Counter(), Counter()
    durations, failures = defaultdict(list), Counter()
    threads, traffic, completions = defaultdict(list), defaultdict(list), defaultdict(list)
    action_times = defaultdict(list)
    pending = {}
    origin, start, stop = None, None, 0
    with (run / "raw.jtl").open(encoding="utf-8-sig", newline="") as stream:
        for sample in csv.DictReader(stream, strict=True):
            phase = sample["phase"]
            if phase not in ("setup", "warmup", "measure"):
                continue
            thread = sample["threadName"]
            role = thread.rsplit(" ", 1)[0]
            if role not in roles:
                raise ValueError(f"В Allure нет роли JMeter {role}")
            timestamp = int(sample["timeStamp"])
            end = timestamp + int(sample["elapsed"])
            origin = timestamp if origin is None else min(origin, timestamp)
            threads[role].append((end, int(sample["grpThreads"])))
            if phase == "setup":
                continue
            traffic[role].append(end)
            action = completed_action(pending, sample, timestamp, end)
            if action:
                completions[role].append(end)
                title, elapsed, passed = action
                if passed:
                    action_times[title].append((end, elapsed))
            if phase != "measure":
                continue
            start = timestamp if start is None else min(start, timestamp)
            stop = max(stop, end)
            users[role].add(thread)
            active.add(int(sample["allThreads"]))
            requests[role] += 1
            errors[role] += sample["success"] != "true"
            if action:
                actions[role] += 1
                if passed:
                    durations[title].append(elapsed)
                else:
                    failures[title] += 1

    if start is None or start >= stop:
        raise ValueError("Нет измерений нагрузки с ненулевой длительностью")
    if requests.total() != totals["sampleCount"] or errors.total() != totals["errorCount"]:
        raise ValueError("Число запросов или ошибок в raw.jtl расходится со сводкой JMeter")

    def rate(count):
        return number(round(count * 1000 / (stop - start), 1))

    yield {
        "type": "table", "title": "Нагрузка на основном этапе",
        "columns": ["Время измерений", "Активные пользователи", "HTTP-запросы", "Запросы в секунду"],
        "widths": [1.1, 1.4, 1, 1.1],
        "rows": [[f"{number(round((stop - start) / 1000, 2))} с",
                  min(active) if len(active) == 1 else f"{min(active)}–{max(active)}",
                  number(requests.total()), rate(requests.total())]],
    }
    ordered = sorted(roles, key=lambda key: (-requests[key], roles[key]))
    rows = [[roles[k], len(users[k]), number(requests[k]), number(errors[k]), rate(requests[k]),
             number(actions[k]), rate(actions[k])] for k in ordered]
    rows.append(["Все роли", sum(map(len, users.values())), number(requests.total()), number(errors.total()),
                 rate(requests.total()), number(actions.total()), rate(actions.total())])
    yield {
        "type": "table", "title": "Результаты по ролям", "repeatTitle": True,
        "columns": ["Роль", "Пользователи", "Запросы", "Запросы\nс ошибкой", "Запр./с", "Операции", "Опер./с"],
        "widths": [133, 86, 62, 76, 49, 61, 49], "cellPadding": 4,
        "rows": rows, "totalRow": True,
    }
    if durations or failures:
        table = operation_table(durations, failures)
        yield table
        slowest = [row[0] for row in table["rows"] if durations[row[0]]][:4]
        for i in range(0, len(slowest), 2):
            yield {
                "type": "chart_row", "title": "Операции с наибольшим P95, мс" if i == 0 else "",
                "charts": [latency_chart(title, action_times[title], origin, start, stop)
                           for title in slowest[i:i + 2]],
            }
    for role in ordered:
        if threads[role]:
            yield role_charts(roles[role], origin, start, stop, threads[role], traffic[role], completions[role])


def operation_table(durations, failures):
    rows = []
    for title in durations.keys() | failures.keys():
        times = durations[title]
        rows.append([title, number(len(times) + failures[title]), failures[title], *percentiles(times),
                     max(times) if times else "—"])
    p95 = 3 + PERCENTILES.index(95)
    rows.sort(key=lambda row: (-(row[p95] if row[p95] != "—" else -1), row[0]))
    return {
        "type": "table", "title": "Длительность операций на основном этапе, мс",
        "columns": ["Операция", "Всего", "Ошибки", *[f"P{p}" for p in PERCENTILES], "Макс."],
        "widths": [178, 52, 56, 44, 44, 44, 44, 49], "cellPadding": 4,
        "highlightColumns": [3, 4, 5, 6], "rows": rows,
    }


def chart_axis(origin, start, stop, interval):
    axis = {"minX": origin, "maxX": stop, "granularity": interval}
    periods = [[(start - origin) / 1000, (stop - origin) / 1000, ""]]
    return axis, periods


def latency_chart(title, samples, origin, start, stop):
    axis, periods = chart_axis(origin, start, stop, 5000)
    groups = defaultdict(list)
    for end, elapsed in samples:
        groups[(end - origin) // 5000].append(elapsed)
    data = {"P99": [], "P95": []}
    for index, values in groups.items():
        left = origin + index * 5000
        midpoint = (left + min(stop, left + 5000)) / 2
        p95, p99 = percentiles(values)[-2:]
        data["P95"].append((midpoint, p95))
        data["P99"].append((midpoint, p99))
    chart = timeline(axis, title, data, periods)
    chart["series"][1]["dashed"] = True
    return chart


def role_charts(title, origin, start, stop, threads, requests, actions):
    duration = stop - origin
    buckets = max(1, round(duration / (1000 if duration < 120_000 else 5000)))
    step = duration / buckets
    axis, periods = chart_axis(origin, start, stop, step)

    def rates(events):
        counts = Counter(min((t - origin) * buckets // duration, buckets - 1) for t in events if t <= stop)
        return [(origin + (i + 0.5) * step, round(counts[i] * 1000 / step, 3)) for i in range(buckets)]

    # grpThreads records the active count when the sample finishes.
    points = []
    for t, count in sorted(threads):
        if t <= stop and (not points or count != points[-1][1]):
            if points:
                points.append((t, points[-1][1]))
            points.append((t, count))
    if not points:
        raise ValueError(f"Нет данных о потоках для роли {title}")
    points.append((stop, points[-1][1]))
    load = timeline(axis, "Активные пользователи", {"Потоки": points}, periods)
    load["interval"] = duration / 1000
    activity = timeline(axis, "Действия", {"HTTP-запросы/с": rates(requests), "Операции/с": rates(actions)}, periods)
    return {"type": "chart_row", "title": title, "charts": [load, activity]}


def main(output):
    run = output.parent
    widgets, env, cases = read_allure(output / "report/index.html")
    roles = {case["fullName"].removeprefix("load."): case["name"] for case in cases}
    if len(roles) != widgets["summary"]["statistic"]["total"]:
        raise ValueError("Число ролей расходится с итогами Allure")
    totals = json.loads((run / "report/statistics.json").read_text(encoding="utf-8"))["Total"]
    blocks = {
        "title": "Нагрузочное тестирование",
        "runId": env.get("Run.id"),
        "sections": list(read_samples(run, roles, totals)),
    }
    summary = output / "summary/summary.json"
    summary.parent.mkdir(parents=True, exist_ok=True)
    summary.write_text(json.dumps(blocks, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    generate(widgets, env, summary, output / "report/summary.pdf")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Каталог allure-data прогона JMeter")
    main(parser.parse_args().output.resolve())
