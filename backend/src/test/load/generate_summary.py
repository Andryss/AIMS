"""Build the load test PDF from Allure and JMeter's raw request samples."""

import argparse
import csv
import json
import sys
from collections import Counter, defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
from jmeter.summary_data import active_users, number, percentiles, timeline
from jmeter.user_actions import completed_action, operation_table, role_table
from summary.generate import generate, read_allure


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
    ordered = dict(sorted(roles.items(), key=lambda item: (-requests[item[0]], item[1])))
    yield role_table(ordered, users, requests, errors, actions, rate)
    if durations or failures:
        table = operation_table(durations, failures, "Длительность операций на основном этапе, мс")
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

    load = active_users(axis, threads, periods)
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
