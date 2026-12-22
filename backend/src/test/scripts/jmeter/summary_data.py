"""Shared metrics and time series from saved JMeter dashboards."""

import hashlib
import json
import re
from math import ceil


PERCENTILES = (50, 90, 95, 99)


def operation_directory(name):
    if re.fullmatch(r"[a-zA-Z0-9][a-zA-Z0-9_-]*", name):
        return name
    return "operation-" + hashlib.sha256(name.encode()).hexdigest()[:16]


def number(value):
    return f"{value:,}".replace(",", " ").replace(".", ",")


def percentiles(durations):
    values = sorted(durations)
    return [values[ceil(p * len(values) / 100) - 1] if values else "—" for p in PERCENTILES]


def graph_data(source, key):
    # Read just the embedded JSON for the existing dashboard chart, never execute JS.
    match = re.search(r"var\s+" + key + r"Infos\s*=\s*\{\s*data:\s*", source)
    if not match:
        raise ValueError(f"В общем отчёте JMeter отсутствует график {key}")
    data, _ = json.JSONDecoder().raw_decode(source, match.end())
    return data["result"]


def timeline(axis, title, data, periods=None):
    origin = axis["minX"]
    series = [{"label": label, "data": [[(t - origin) / 1000, v] for t, v in sorted(points)]}
              for label, points in data.items() if points]
    if not series:
        raise ValueError(f"Нет данных JMeter для графика «{title}»")
    return {"type": "chart", "chart": "time_series", "title": title, "series": series,
            "duration": (axis["maxX"] - origin) / 1000, "interval": axis["granularity"] / 1000,
            "periods": periods or []}


def active_users(axis, threads, periods):
    """JMeter records the active thread count when a request finishes."""
    points = []
    for t, count in sorted(threads):
        if t > axis["maxX"]:
            break
        if not points or points[-1][1] != count:
            if points:
                points.append((t, points[-1][1]))
            points.append((t, count))
    if not points:
        raise ValueError("Нет данных об активных потоках JMeter")
    points.append((axis["maxX"], points[-1][1]))
    chart = timeline(axis, "Активные пользователи", {"Потоки": points}, periods)
    chart["interval"] = chart["duration"]
    return chart


def response_times(source, axis, periods=None):
    graph = graph_data(source, "responseTimePercentilesOverTime")
    data = {s["label"]: s["data"] for s in graph["series"]}
    return timeline(axis, "Время ответа на успешные запросы, мс",
                    {"P99": data.get("99th percentile"), "P95": data.get("95th percentile")}, periods)
