"""Build JMeter and Allure reports from a completed run directory.

Usage: report.py RUN --type {performance,load,stress} [--allure-output DIR]
       [--jmeter-exit-code CODE]
Reads raw.jtl, measured.jtl (extracted from raw.jtl for load/stress), and jmeter.exit.
Writes HTML dashboards, PNG charts, Allure results and a PDF summary under RUN;
--allure-output sets the link to the latest Allure report.
The type selects the plan/properties, grouping by operations or roles, and charts.
"""

import argparse
import csv
import hashlib
import json
import re
import shutil
import subprocess
import sys
import time
import uuid
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path

from PIL import Image

from charts import export_charts
from summary_data import operation_directory

ROOT = Path(__file__).resolve().parents[2]
ALLURE_OUTPUT = ROOT.parents[1] / "target/custom-tests"


def write_json(path, value):
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2), encoding="utf-8")


def operation_metadata(run, load=False, report_type=None):
    metadata = {}
    kind = report_type or ("load" if load else "performance")
    plan = run / "plan.jmx"
    if not plan.is_file() and run.parent.name == "scenarios":
        plan = run.parent.parent / "plan.jmx"
    if not plan.is_file():
        plan = ROOT / kind / f"{kind}.jmx"
    for tree in ET.parse(plan).iter("hashTree"):
        children = list(tree)
        for group, content in zip(children, children[1:]):
            if group.tag != "ThreadGroup":
                continue
            parameters = content.find("./UserParameters[@testname='Operation metadata']")
            if parameters is not None:
                names = parameters.findall("./collectionProp[@name='UserParameters.names']/stringProp")
                values = parameters.find("./collectionProp[@name='UserParameters.thread_values']/collectionProp")
                fields = {name.text: value.text for name, value in zip(names, values)}
                metadata[group.get("testname")] = {
                    "title": fields["testTitle"], "description": fields["testDescription"],
                    "feature": fields.get("testFeature", ""), "story": fields.get("testStory", ""),
                }
    write_json(run / "metadata.json", metadata)
    return metadata


def samples(path):
    if path.exists():
        with path.open(encoding="utf-8-sig", newline="") as stream:
            yield from csv.DictReader(stream, strict=True)


def thread_group(row):
    return re.sub(r" \d+-\d+$", "", row["threadName"])


def select_samples(source, target, predicate, *, business_operations=False):
    target.parent.mkdir(parents=True, exist_ok=True)
    with source.open(encoding="utf-8-sig", newline="") as stream, target.open("w", encoding="utf-8", newline="") as output:
        header = stream.readline()
        reader = csv.DictReader(stream, fieldnames=next(csv.reader([header])), strict=True)
        if not reader.fieldnames:
            raise ValueError("В JTL нет заголовка.")
        writer = csv.DictWriter(output, reader.fieldnames)
        output.write(header)  # JMeter identifies quoted custom-variable column names.
        for row in reader:
            if predicate(row):
                # JMeter excludes its transaction marker from Total, even when
                # only parent samples are saved. Preserve the original JTL and
                # count each measured business action once in the dashboard.
                if business_operations and row["responseMessage"].startswith("Number of samples in transaction"):
                    row["responseMessage"] = "Business operation"
                writer.writerow(row)


def load_operations(run, load=False, verify=True):
    if load:
        select_samples(run / "raw.jtl", run / "measured.jtl", lambda row: row.get("phase") == "measure")
    operations, threads, last_measure = {}, {}, {}
    expected, actual, verified = Counter(), Counter(), set()

    def record(name, row):
        start = int(row["timeStamp"])
        stop = start + int(row["elapsed"])
        operation = operations.setdefault(name, {
            "name": name, "start": start, "stop": stop,
            "measured": False, "failure_count": 0, "failures": [], "issues": [],
        })
        operation["start"] = min(operation["start"], start)
        operation["stop"] = max(operation["stop"], stop)
        return operation

    for row in samples(run / "measured.jtl"):
        name = thread_group(row) if load else row["label"]
        record(name, row)["measured"] = True
        thread = row["threadName"]
        threads[thread] = name
        expected[thread] += 1
        last_measure[thread] = max(last_measure.get(thread, 0), int(row["timeStamp"]) + int(row["elapsed"]))
    for row in samples(run / "raw.jtl"):
        thread = row["threadName"]
        operation = record(threads.get(thread, thread_group(row)), row)
        actual[thread] += row.get("phase") == "measure"
        if (row.get("phase") == "verify" and int(row["timeStamp"]) >= last_measure.get(thread, 0)
                and (not load or row["label"] == thread_group(row) + "/verify-complete")):
            verified.add(thread)
        if row["success"] != "true":
            operation["failure_count"] += 1
            if len(operation["failures"]) < 20:
                operation["failures"].append({key: row.get(key, "") for key in
                                             ("phase", "label", "responseCode", "failureMessage", "responseMessage")})
    for thread, name in threads.items():
        if actual[thread] != expected[thread] or (verify and thread not in verified):
            operations[name]["issues"].append(f"В raw.jtl неполные измерения или нет финальной проверки потока {thread}.")
    return operations


def export_jmeter(run, report, operation=None, *, samples_path=None, properties_path=None):
    report.parent.mkdir(parents=True, exist_ok=True)
    command = ["jmeter", "-g", str(samples_path or run / "measured.jtl"), "-q", str(properties_path or Path(__file__).with_name("performance.properties")),
               "-o", str(report), "-j", str(report.parent / "report.log")]
    if operation is not None:
        command.append("-Jjmeter.reportgenerator.sample_filter=^" + re.escape(operation) + "$")
    with (report.parent / "report-console.log").open("w", encoding="utf-8") as console:
        subprocess.run(command, cwd=report.parent, stdout=console, stderr=subprocess.STDOUT, check=True)
    return json.loads((report / "statistics.json").read_text(encoding="utf-8"))


def make_case(operation, statistics, problem, load=False, stress=False):
    name = operation["name"]
    kind = "stress" if stress else "load" if load else "performance"
    identity = hashlib.sha256((kind + ":" + name).encode()).hexdigest()
    messages = [problem] if problem else operation["issues"]
    status = "broken" if messages else "passed"
    if not messages and (operation["failure_count"] or (statistics and statistics["errorCount"])):
        status = "failed"
        messages = [f"{r['phase']}/{r['label']}: {r['failureMessage'] or r['responseMessage']}"
                    for r in operation["failures"]] or [f"Ошибок измерения: {statistics['errorCount']}"]
    elif not messages and not statistics:
        status, messages = "broken", ["Для операции отсутствуют измерения JMeter."]
    return {
        "uuid": str(uuid.uuid4()), "historyId": identity, "testCaseId": identity,
        "fullName": kind + "." + name, "name": operation.get("title") or name,
        "description": operation.get("description", ""), "status": status, "stage": "finished",
        "start": operation["start"], "stop": operation["stop"],
        "statusDetails": {"message": "\n".join(messages)},
        "labels": [{"name": key, "value": value} for key, value in (
            ("parentSuite", "Стрессовое тестирование" if stress else "Нагрузочное тестирование" if load else "Тестирование производительности"),
            ("feature", None if load else operation.get("feature")), ("story", None if load else operation.get("story")),
            ("framework", "JMeter"), ("package", kind)) if value],
        "attachments": [], "steps": [],
    }


def attach_chart(results, source, title):
    name = f"{uuid.uuid4()}-attachment.webp"
    with Image.open(source) as image:
        image = image.resize((round(image.width * 0.75), round(image.height * 0.75)), Image.Resampling.LANCZOS)
        image.save(results / name, "WEBP", quality=80, method=6)
    return {"name": title, "source": name, "type": "image/webp"}


def link(path, target):
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary = path.with_name(f".{path.name}-{uuid.uuid4()}")
    temporary.symlink_to(target, target_is_directory=True)
    temporary.replace(path)


def publish_allure(run, output, latest):
    baseline = output / "history-before"
    if not baseline.exists():
        if (latest / "history").is_dir():
            shutil.copytree(latest / "history", baseline)
        else:
            baseline.mkdir()
    shutil.rmtree(output / "history", ignore_errors=True)
    shutil.copytree(baseline, output / "history")
    subprocess.run(["bash", str(ROOT / "scripts/report.sh"), str(output)], check=True)
    link(run / "allure-report", output / "report")
    if latest != output:
        link(latest, output)


def generate(run, allure_output, report_type, jmeter_exit=None):
    is_stress = report_type == "stress"
    load = report_type in ("load", "stress")
    run, allure_output = run.resolve(), allure_output.absolute()
    run.mkdir(parents=True, exist_ok=True)
    problem = ""
    try:
        if jmeter_exit is not None:
            (run / "jmeter.exit").write_text(str(jmeter_exit), encoding="utf-8")
        jmeter_exit = int((run / "jmeter.exit").read_text()) if (run / "jmeter.exit").exists() else 0
        metadata = operation_metadata(run, load, report_type)
        # Native Stop Test can finish stress before the final verification block.
        operations = load_operations(run, load, verify=not is_stress)
    except (OSError, ValueError, TypeError, KeyError, csv.Error, ET.ParseError) as error:
        jmeter_exit = jmeter_exit or 0
        operations = {}
        metadata = operation_metadata(run, load, report_type) if load else {}
        problem = f"Не удалось прочитать результаты JMeter: {error}"
    for path in (run / "report", run / "operations", run / "roles"):
        shutil.rmtree(path, ignore_errors=True)
    if load and not operations:
        operations = {name: {"name": name, "start": 0, "stop": 0, "measured": False, "failure_count": 0, "failures": [], "issues": [problem or "Нет результатов JMeter."]} for name in metadata}
    if not operations:
        now = int(time.time() * 1000)
        operations["execution"] = {"name": "Выполнение JMeter", "start": now, "stop": now,
                                   "measured": False, "failure_count": 0, "failures": [], "issues": ["Нет результатов JMeter."]}
    problem = problem or (f"JMeter завершился с кодом {jmeter_exit}." if jmeter_exit else "")
    settings = ({"properties_path": Path(__file__).with_name(f"{report_type}.properties")} if load
                else {"samples_path": run / "dashboard.jtl"})
    if not load and (run / "performance.properties").is_file():
        settings["properties_path"] = run / "performance.properties"
    measured = any(op["measured"] for op in operations.values())
    if measured:
        try:
            if not load:
                select_samples(run / "measured.jtl", run / "dashboard.jtl", lambda row: True,
                               business_operations=True)
            export_jmeter(run, run / "report", **settings)
        except (OSError, ValueError, subprocess.CalledProcessError) as error:
            problem = f"Не удалось сформировать общий отчёт JMeter: {error}"
    output = run / "allure-data"
    results = output / "results.tmp"
    shutil.rmtree(results, ignore_errors=True)
    results.mkdir(parents=True)
    broken = bool(problem) or not measured
    failed = False
    for name, operation in sorted(operations.items()):
        operation.update(metadata.get(name, {}))
        charts, statistics, error = [], None, problem
        if operation["measured"]:
            try:
                report = run / ("roles" if load else "operations") / operation_directory(name) / "report"
                if load:
                    source = report.parent / "measured.jtl"
                    select_samples(run / "measured.jtl", source, lambda row: thread_group(row) == name)
                    statistics = export_jmeter(run, report, samples_path=source, **settings)["Total"]
                else:
                    statistics = export_jmeter(run, report, name, **settings)[name]
                charts = export_charts(report, report_type)
            except (OSError, ValueError, KeyError, RuntimeError, subprocess.CalledProcessError) as exception:
                error = f"Не удалось сформировать отчёт операции {name}: {exception}"
        case = make_case(operation, statistics, error, load, is_stress)
        case["uuid"] = str(uuid.uuid5(uuid.NAMESPACE_URL, f"{report_type}:{run}:{name}"))
        broken |= case["status"] == "broken"
        failed |= case["status"] == "failed"
        for title, path in charts:
            attachment = attach_chart(results, path, title)
            if load:
                case["attachments"].append(attachment)
            else:
                case["steps"].append({"name": title, "status": case["status"], "stage": "finished",
                                      "attachments": [attachment]})
        if operation["failures"] and (not load or is_stress):
            path = results / f"{uuid.uuid4()}-attachment.json"
            write_json(path, {"total": operation["failure_count"], "first_failures": operation["failures"]})
            case["steps"].append({"name": "Ошибки этапов JMeter", "status": case["status"], "stage": "finished",
                                  "attachments": [{"name": "Диагностика", "source": path.name, "type": "application/json"}]})
        write_json(results / f"{case['uuid']}-result.json", case)
    shutil.rmtree(output / "results", ignore_errors=True)
    results.rename(output / "results")
    try:
        publish_allure(run, output, allure_output)
    except (OSError, subprocess.CalledProcessError) as error:
        if not is_stress:
            raise
        print(f"Не удалось сформировать Allure: {error}", file=sys.stderr)
        return 2
    print(f"JMeter: {run / 'report/index.html'}\nДетализация: {run / ('roles' if load else 'operations')}")
    print(f"Allure прогона: {run / 'allure-report/index.html'}\nПоследний Allure: {allure_output / 'report/index.html'}")
    # Stress can stop on the very first setup request, before the dashboard exists.
    setup_failed = is_stress and not measured and not problem and any(op["failure_count"] for op in operations.values())
    if setup_failed or (measured and (run / "report/statistics.json").is_file()):
        subprocess.run([sys.executable, "-B", str(ROOT / report_type / "generate_summary.py"), str(output)], check=True)
        print(f"Сводный отчёт: {output / 'report/summary.pdf'}")
    if is_stress:
        return 2 if jmeter_exit or broken else 1 if failed else 0
    return jmeter_exit or (2 if broken else 1 if failed else 0)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run", type=Path, help="Run directory containing JTL files")
    parser.add_argument("--type", dest="report_type", choices=("performance", "load", "stress"), required=True,
                        help="Select operation/role grouping and chart set")
    parser.add_argument("--allure-output", type=Path, help="Link to the latest Allure data/report")
    parser.add_argument("--jmeter-exit-code", type=int, help="Override the saved JMeter exit code")
    args = parser.parse_args()
    output = args.allure_output or ALLURE_OUTPUT / f"{args.report_type}-test"
    try:
        code = generate(args.run, output, args.report_type, args.jmeter_exit_code)
    except (OSError, ValueError, TypeError, KeyError, subprocess.CalledProcessError) as error:
        if args.report_type != "stress":
            raise
        print(f"Не удалось обработать стрессовый прогон: {error}", file=sys.stderr)
        code = 2
    raise SystemExit(code)
