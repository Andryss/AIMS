"""Combine threshold and holding runs without mixing their JMeter measurements."""

import argparse
import json
import shutil
import subprocess
import sys
import uuid
from datetime import datetime, timezone
from pathlib import Path
from tempfile import mkdtemp

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts/jmeter"))
from report import ALLURE_OUTPUT, link, publish_allure, write_json
from generate_summary import main as generate_summary

PHASES = (("threshold", "Стрессовое тестирование (порог отказа)"),
          ("hold", "Стрессовое тестирование (удержание нагрузки)"))


def copy_attachments(items, source, target, phase):
    for item in items:
        for attachment in item.get("attachments", []):
            name = attachment["source"]
            if Path(name).name != name:
                raise ValueError(f"Некорректное имя вложения Allure: {name}")
            attachment["source"] = phase + "-" + name
            shutil.copyfile(source / name, target / attachment["source"])
        copy_attachments(item.get("steps", []), source, target, phase)


def combine(run, sources, latest):
    titles = dict(PHASES)
    sources = [{**phase, "title": titles[phase["key"]]} for phase in sources]
    output = run / "allure-data"
    results = output / "results.tmp"
    shutil.rmtree(results, ignore_errors=True)
    results.mkdir(parents=True)
    statuses = set()
    for phase in sources:
        source = Path(phase["path"]) / "allure-data/results"
        cases = sorted(source.glob("*-result.json"))
        if not cases:
            raise ValueError(f"Нет результатов Allure в {source}; сначала сформируйте отчёт этого прогона.")
        if phase["key"] == "threshold":
            phase["conclusion"] = ("Для поиска порога всем сценариям присвоен одинаковый статус passed. "
                                   "Фактические отказы приведены в показателях JMeter и диагностике Allure.")
        for path in cases:
            case = json.loads(path.read_text(encoding="utf-8"))
            if not case["fullName"].startswith("stress."):
                raise ValueError(f"{path}: результат не относится к стресс-тестированию.")
            if phase["key"] == "threshold":
                case["status"] = "passed"
                case["description"] = case.get("description", "") + "\n\n" + phase["conclusion"]
            case["fullName"] = "stress." + phase["key"] + "." + case["fullName"].removeprefix("stress.")
            identity = uuid.uuid5(uuid.NAMESPACE_URL, case["fullName"]).hex
            case.update(historyId=identity, testCaseId=identity,
                        uuid=str(uuid.uuid5(uuid.NAMESPACE_URL, f"{run}:{identity}")))
            case["labels"] = [label for label in case["labels"]
                              if label["name"] not in ("parentSuite", "suite", "subSuite")]
            case["labels"] += [{"name": "parentSuite", "value": "Стрессовое тестирование"},
                               {"name": "suite", "value": phase["title"]}]
            copy_attachments([case], source, results, phase["key"])
            write_json(results / f"{case['uuid']}-result.json", case)
            statuses.add(case["status"])
        link(run / "runs" / phase["key"], Path(phase["path"]))
    shutil.rmtree(output / "results", ignore_errors=True)
    results.rename(output / "results")
    write_json(run / "runs.json", sources)
    publish_allure(run, output, latest)
    generate_summary(output)
    print(f"Results: {run}\nAllure: {run / 'allure-report/index.html'}\nPDF: {output / 'report/summary.pdf'}")
    for phase in sources:
        print(f"JMeter — {phase['title']}: {run / 'runs' / phase['key'] / 'report/index.html'}")
    return 2 if statuses - {"passed", "failed"} else 1 if "failed" in statuses else 0


def main(args):
    paths = [path.resolve() for path in args.runs]
    latest = args.allure_output or ALLURE_OUTPUT / "stress-test"
    if len(paths) == 1:
        run = paths[0]
        manifest = run / "runs.json"
        if manifest.is_file():
            return combine(run, json.loads(manifest.read_text(encoding="utf-8")), latest)
        command = [sys.executable, "-B", str(Path(__file__).resolve().parents[1] / "scripts/jmeter/report.py"),
                   str(run), "--type", "stress", "--allure-output", str(latest)]
        return subprocess.run(command).returncode
    if len(paths) != 2 or paths[0] == paths[1]:
        raise ValueError("Укажите один каталог для пересборки либо два разных прогона: поиск порога и удержание.")
    for path in paths:
        if not (path / "raw.jtl").is_file():
            raise ValueError(f"В {path} нет raw.jtl отдельного стресс-прогона.")
    run = Path(mkdtemp(prefix=datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ-combined-"),
                       dir=paths[0].parent))
    sources = [{"key": key, "title": title, "path": str(path)}
               for (key, title), path in zip(PHASES, paths)]
    return combine(run, sources, latest)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("runs", nargs="+", type=Path)
    parser.add_argument("--allure-output", type=Path)
    try:
        raise SystemExit(main(parser.parse_args()))
    except (OSError, ValueError, KeyError, subprocess.CalledProcessError) as error:
        print(f"Не удалось сформировать стрессовый отчёт: {error}", file=sys.stderr)
        raise SystemExit(2)
