"""Measurements shared by the volume Allure and PDF reports."""

import csv
import json
import time
from collections import Counter, defaultdict
from decimal import Decimal, InvalidOperation


MAX_BYTES_PER_INCIDENT = 80_000_000
MEASUREMENTS = ("metrics-baseline", "metrics-batch", "metrics-final")
ACTIONS = ("create-incident", "scenario-complete", "update-incident", "upload-file", "download-file")


def read_snapshot(row):
    return dict(phase=row["phase"],
                incidents=int(Decimal(row["incident_count"])),
                database_bytes=int(Decimal(row["database_bytes"])),
                storage_bytes=int(Decimal(row["storage_bytes"])))


def volume_summary(run):
    """Use JMeter verdicts; calculate growth from its recorded measurements."""
    snapshots, delta, counts, issues, problems = [], {}, Counter(), [], []
    scenarios = defaultdict(Counter)
    profile = {}
    start = stop = cost = None
    try:
        with (run / "raw.jtl").open(encoding="utf-8-sig", newline="") as stream:
            for row in csv.DictReader(stream, strict=True):
                if not profile and row.get("settings"):
                    profile = json.loads(row["settings"])
                timestamp = int(row["timeStamp"])
                start = timestamp if start is None else min(start, timestamp)
                stop = max(stop or 0, timestamp + int(row["elapsed"]))
                label = row["label"]
                if row["success"] != "true":
                    if len(issues) < 20:
                        issues.append(f"{label}: {row.get('failureMessage') or row.get('responseMessage')}")
                    continue
                counts[label] += 1
                if label in MEASUREMENTS:
                    snapshots.append(read_snapshot(row))
                elif row.get("scenario_type"):
                    scenario = scenarios[row.get("scenario_type") or "Прочие"]
                    scenario[label] += 1
                    if label == "upload-file":
                        if row.get("file_bytes", "").isdigit():
                            scenario["file_bytes"] += int(row["file_bytes"])
                        else:
                            scenario["missing_sizes"] += 1

        expected = profile["batch_size"] * profile["batches"]
        created, completed = counts["create-incident"], counts["scenario-complete"]
        if not created or created != completed or completed != expected:
            issues.append(f"Создано {created}, завершено сценариев {completed} из {expected}.")
        if not snapshots or snapshots[0]["phase"] != "baseline" or snapshots[-1]["phase"] != "final":
            problems.append("Нет исходного или финального замера.")
        if int((run / "jmeter.exit").read_text()):
            problems.append("JMeter завершился с ненулевым кодом.")
        if snapshots:
            first, last = snapshots[0], snapshots[-1]
            delta = {key: last[key] - first[key] for key in ("database_bytes", "storage_bytes")}
            delta["total_bytes"] = sum(delta.values())
        if not issues and not problems:
            cost = delta["total_bytes"] / created
            if cost > MAX_BYTES_PER_INCIDENT:
                issues.append("Превышен лимит расхода 80 МБ на инцидент.")
    except (OSError, ValueError, TypeError, KeyError, InvalidOperation, csv.Error) as error:
        problems.append(f"Не удалось прочитать результаты: {error}")
    status = "broken" if problems else "failed" if issues else "passed"
    if start is None:
        start = stop = int(time.time() * 1000)
    return dict(status=status, snapshots=snapshots, created=counts["create-incident"],
                completed=counts["scenario-complete"], scenarios=dict(scenarios),
                counts=dict(counts), delta=delta, bytes_per_incident=cost,
                issues=problems + issues, start=start, stop=stop)
