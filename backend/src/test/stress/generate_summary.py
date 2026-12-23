"""Generate the stress-test summary from the saved Allure and JMeter results."""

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


def samples(path):
    with path.open(encoding="utf-8-sig", newline="") as stream:
        for row in csv.DictReader(stream, strict=True):
            start = int(row["timeStamp"])
            yield row, start, start + int(row["elapsed"])


def error_reason(row):
    code = row["responseCode"]
    if "TimeoutException" in code or "timed out" in row["responseMessage"].lower():
        return "Тайм-аут"
    if code.isdigit():
        return f"HTTP {code}" if int(code) >= 400 else "Ошибка проверки ответа"
    return "Ошибка соединения"


def charts(origin, stop, threads, responses, completions, first_error):
    # Even windows keep the last rate comparable to the others. Bucket by completion time.
    duration = max(1, stop - origin)
    windows = max(1, round(duration / 5000))
    step = duration / windows
    axis = {"minX": origin, "maxX": stop, "granularity": step}
    periods = [[first_error["time"], duration / 1000, ""]] if first_error else []

    def window(t):
        return min((t - origin) * windows // duration, windows - 1)

    def series(title, data):
        return timeline(axis, title, data, periods)

    def per_second(counts):
        return [(origin + (i + 0.5) * step, round(counts[i] * 1000 / step, 2))
                for i in range(windows)]

    requests = Counter()
    codes = defaultdict(Counter)
    groups = defaultdict(list)
    for t, elapsed, code in responses:
        i = window(t)
        requests[i] += 1
        codes[code][i] += 1
        if elapsed is not None:
            groups[i].append(elapsed)

    active = active_users(axis, threads, periods)
    activity = series("Действия всех пользователей в секунду", {
        "HTTP-запросы/с": per_second(requests),
        "Операции/с": per_second(Counter(window(t) for t in completions)),
    })
    yield {"type": "chart_row", "title": "Динамика нагрузки", "height": 82, "charts": [active, activity]}

    row = []
    if groups:
        data = {"P99": [], "P95": []}
        for i, values in groups.items():
            t = origin + (i + 0.5) * step
            p95, p99 = percentiles(values)[-2:]
            data["P95"].append((t, p95))
            data["P99"].append((t, p99))
        latency = series("Время успешного ответа, мс", data)
        latency["series"][1]["dashed"] = True
        row.append(latency)
    statuses = timeline(axis, "Ответы в секунду по кодам HTTP",
                        {name: per_second(counts) for name, counts in sorted(codes.items())})
    if first_error:
        statuses["event"] = first_error
    row.append(statuses)
    yield {"type": "chart_row", "height": 82, "charts": row}


def sections(run, roles):
    users = defaultdict(set)
    threads, responses, completions = [], [], []
    origin, stop = None, 0
    first_failure = None
    # Setup and verification can also trigger JMeter's Stop Test rule.
    for sample, start, end in samples(run / "raw.jtl"):
        role = sample["threadName"].rsplit(" ", 1)[0]
        if role not in roles:
            raise ValueError(f"В Allure нет роли JMeter {role}")
        users[role].add(sample["threadName"])
        origin = start if origin is None else min(origin, start)
        stop = max(stop, end)
        threads.append((end, int(sample["allThreads"])))
        if sample["success"] != "true":
            first_failure = end if first_failure is None else min(first_failure, end)
    if not threads:
        raise ValueError("В raw.jtl нет результатов стрессового тестирования")

    requests, errors, actions = Counter(), Counter(), Counter()
    durations, failures, pending = defaultdict(list), Counter(), {}
    first, last = None, 0
    for sample, start, end in samples(run / "measured.jtl"):
        role = sample["threadName"].rsplit(" ", 1)[0]
        if sample["threadName"] not in users[role] or start < origin or end > stop:
            raise ValueError("Измерения в measured.jtl не соответствуют потокам или времени прогона raw.jtl")
        first = start if first is None else min(first, start)
        last = max(last, end)
        requests[role] += 1
        passed = sample["success"] == "true"
        errors[role] += not passed
        code = sample["responseCode"]
        label = f"HTTP {code}" if code.isdigit() else error_reason(sample)
        responses.append((end, end - start if passed else None, label))
        action = completed_action(pending, sample, start, end)
        if action:
            title, elapsed, successful = action
            actions[role] += 1
            completions.append(end)
            if successful:
                durations[title].append(elapsed)
            else:
                failures[title] += 1

    if not responses:
        yield {"type": "text", "text": "JMeter не зарегистрировал запросов на этапе измерений."}
        return

    totals = json.loads((run / "report/statistics.json").read_text(encoding="utf-8"))["Total"]
    if requests.total() != totals["sampleCount"] or errors.total() != totals["errorCount"]:
        raise ValueError("Число запросов или ошибок в measured.jtl расходится со сводкой JMeter")

    def rate(count):
        return number(round(count * 1000 / (last - first), 1)) if last > first else "—"

    yield {
        "type": "table", "title": "Фактическая нагрузка",
        "columns": ["Пик пользователей", "HTTP-запросы", "Запр./с", "Операции", "Опер./с", "Запросы с ошибкой"],
        "widths": [112, 90, 60, 75, 58, 117], "cellPadding": 4,
        "rows": [[max(n for _, n in threads), number(requests.total()), rate(requests.total()),
                  number(actions.total()), rate(actions.total()), number(errors.total())]],
    }
    first_error = {"time": (first_failure - origin) / 1000} if first_failure is not None else None
    yield from charts(origin, stop, threads, responses, completions, first_error)
    ordered = {key: roles[key] for key in sorted(users, key=lambda k: (-requests[k], roles[k]))}
    yield {**role_table(ordered, users, requests, errors, actions, rate), "verticalPadding": 5}
    if durations or failures:
        table = operation_table(durations, failures, "Длительность завершённых операций, мс")
        yield {**table, "verticalPadding": 5, "repeatTitle": True}


def main(output, *, title="Стрессовое тестирование", pdf=None, evaluation=None, conclusion=None):
    manifest = output.parent / "runs.json"
    if manifest.is_file():
        from pypdf import PdfWriter

        _, _, combined_cases = read_allure(output / "report/index.html")
        writer = PdfWriter()
        for phase in json.loads(manifest.read_text(encoding="utf-8")):
            part = output / "summary" / (phase["key"] + ".pdf")
            phase_cases = [case for case in combined_cases
                           if case["fullName"].startswith("stress." + phase["key"] + ".")]
            main(Path(phase["path"]) / "allure-data", title=phase["title"], pdf=part,
                 evaluation=phase_cases, conclusion=phase.get("conclusion"))
            writer.append(part, outline_item=phase["title"], import_outline=False)
        writer.add_metadata({"/Title": "Стрессовое тестирование", "/Author": "AIMS"})
        writer.write(output / "report/summary.pdf")
        return
    widgets, env, cases = read_allure(output / "report/index.html")
    if evaluation is not None:
        counts = Counter(case["status"] for case in evaluation)
        widgets["summary"]["statistic"] = {status: counts[status]
                                           for status in ("passed", "failed", "broken", "skipped", "unknown")}
        widgets["summary"]["statistic"]["total"] = len(evaluation)
    roles = {case["fullName"].removeprefix("stress."): case["name"] for case in cases}
    blocks = {"title": title, "runId": env.get("Run.id"),
              "sections": ([{"type": "conclusion", "text": conclusion}] if conclusion else [])
                          + list(sections(output.parent, roles))}
    summary = pdf.with_suffix(".json") if pdf else output / "summary/summary.json"
    summary.parent.mkdir(parents=True, exist_ok=True)
    summary.write_text(json.dumps(blocks, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    generate(widgets, env, summary, pdf or output / "report/summary.pdf")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Каталог allure-data прогона JMeter")
    main(parser.parse_args().output.resolve())
