"""Build JMeter dashboards, capture charts and create Allure operation cards."""

import argparse
import csv
import hashlib
import json
import re
import shutil
import subprocess
import time
import uuid
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path

from charts import export_charts

ROOT = Path(__file__).resolve().parent.parent
ALLURE_OUTPUT = ROOT.parents[2] / "target/custom-tests/performance-test"


def write_json(path, value):
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2), encoding="utf-8")


def operation_metadata(run):
    metadata = {}
    for tree in ET.parse(ROOT / "performance.jmx").iter("hashTree"):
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


def operation_directory(name):
    if re.fullmatch(r"[a-zA-Z0-9][a-zA-Z0-9_-]*", name):
        return name
    return "operation-" + hashlib.sha256(name.encode()).hexdigest()[:16]


def samples(path):
    if path.exists():
        with path.open(encoding="utf-8-sig", newline="") as stream:
            yield from csv.DictReader(stream)


def load_operations(run):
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
        record(row["label"], row)["measured"] = True
        thread = row["threadName"]
        threads[thread] = row["label"]
        expected[thread] += 1
        last_measure[thread] = max(last_measure.get(thread, 0), int(row["timeStamp"]) + int(row["elapsed"]))
    for row in samples(run / "raw.jtl"):
        thread = row["threadName"]
        operation = record(threads.get(thread, re.sub(r" \d+-\d+$", "", thread)), row)
        actual[thread] += row.get("phase") == "measure"
        if row.get("phase") == "verify" and int(row["timeStamp"]) >= last_measure.get(thread, 0):
            verified.add(thread)
        if row["success"] != "true":
            operation["failure_count"] += 1
            if len(operation["failures"]) < 20:
                operation["failures"].append({key: row.get(key, "") for key in
                                             ("phase", "label", "responseCode", "failureMessage", "responseMessage")})
    for thread, name in threads.items():
        if actual[thread] != expected[thread] or thread not in verified:
            operations[name]["issues"].append(f"В raw.jtl неполные измерения или нет финальной проверки потока {thread}.")
    return operations


def export_jmeter(run, report, operation=None):
    report.parent.mkdir(parents=True, exist_ok=True)
    command = ["jmeter", "-g", str(run / "measured.jtl"), "-q", str(ROOT / "config/performance.properties"),
               "-o", str(report), "-j", str(report.parent / "report.log")]
    if operation is not None:
        command.append("-Jjmeter.reportgenerator.sample_filter=^" + re.escape(operation) + "$")
    with (report.parent / "report-console.log").open("w", encoding="utf-8") as console:
        subprocess.run(command, cwd=report.parent, stdout=console, stderr=subprocess.STDOUT, check=True)
    return json.loads((report / "statistics.json").read_text(encoding="utf-8"))


def make_case(operation, statistics, problem):
    name = operation["name"]
    identity = hashlib.sha256(("performance:" + name).encode()).hexdigest()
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
        "fullName": "performance." + name, "name": operation.get("title") or name,
        "description": operation.get("description", ""), "status": status, "stage": "finished",
        "start": operation["start"], "stop": operation["stop"],
        "statusDetails": {"message": "\n".join(messages)},
        "labels": [{"name": key, "value": value} for key, value in (
            ("parentSuite", "Тестирование производительности"),
            ("feature", operation.get("feature")), ("story", operation.get("story")),
            ("framework", "JMeter"), ("package", "performance")) if value],
        "attachments": [], "steps": [],
    }


def attach_file(results, source, title, mime):
    name = f"{uuid.uuid4()}-attachment{source.suffix}"
    shutil.copyfile(source, results / name)
    return {"name": title, "source": name, "type": mime}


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
    subprocess.run(["bash", str(ROOT.parent / "scripts/report.sh"), str(output)], check=True)
    link(run / "allure-report", output / "report")
    if latest != output:
        link(latest, output)


def generate(run, allure_output, jmeter_exit=None):
    run, allure_output = run.resolve(), allure_output.absolute()
    run.mkdir(parents=True, exist_ok=True)
    problem = ""
    try:
        if jmeter_exit is not None:
            (run / "jmeter.exit").write_text(str(jmeter_exit), encoding="utf-8")
        jmeter_exit = int((run / "jmeter.exit").read_text()) if (run / "jmeter.exit").exists() else 0
        metadata = operation_metadata(run)
        operations = load_operations(run)
    except (OSError, ValueError, KeyError, csv.Error, ET.ParseError) as error:
        jmeter_exit = jmeter_exit or 0
        metadata, operations = {}, {}
        problem = f"Не удалось прочитать результаты JMeter: {error}"
    for path in (run / "report", run / "operations"):
        shutil.rmtree(path, ignore_errors=True)
    if not operations:
        now = int(time.time() * 1000)
        operations["execution"] = {"name": "Выполнение JMeter", "start": now, "stop": now,
                                   "measured": False, "failure_count": 0, "failures": [], "issues": ["Нет результатов JMeter."]}
    problem = problem or (f"JMeter завершился с кодом {jmeter_exit}." if jmeter_exit else "")
    measured = any(op["measured"] for op in operations.values())
    if measured:
        try:
            export_jmeter(run, run / "report")
        except (OSError, ValueError, subprocess.CalledProcessError) as error:
            problem = f"Не удалось сформировать общий отчёт JMeter: {error}"
    output = run / "allure-data"
    results = output / "results.tmp"
    shutil.rmtree(results, ignore_errors=True)
    results.mkdir(parents=True)
    broken = bool(problem) or not measured
    for name, operation in sorted(operations.items()):
        operation.update(metadata.get(name, {}))
        charts, statistics, error = [], None, problem
        if operation["measured"]:
            try:
                report = run / "operations" / operation_directory(name) / "report"
                statistics = export_jmeter(run, report, name)[name]
                charts = export_charts(report)
            except (OSError, ValueError, KeyError, RuntimeError, subprocess.CalledProcessError) as exception:
                error = f"Не удалось сформировать отчёт операции {name}: {exception}"
        case = make_case(operation, statistics, error)
        case["uuid"] = str(uuid.uuid5(uuid.NAMESPACE_URL, f"performance:{run}:{name}"))
        broken |= case["status"] == "broken"
        for title, path in charts:
            case["steps"].append({"name": title, "status": case["status"], "stage": "finished",
                                  "attachments": [attach_file(results, path, title, "image/png")]})
        if operation["failures"]:
            path = results / f"{uuid.uuid4()}-attachment.json"
            write_json(path, {"total": operation["failure_count"], "first_failures": operation["failures"]})
            case["steps"].append({"name": "Ошибки этапов JMeter", "status": case["status"], "stage": "finished",
                                  "attachments": [{"name": "Диагностика", "source": path.name, "type": "application/json"}]})
        write_json(results / f"{case['uuid']}-result.json", case)
    shutil.rmtree(output / "results", ignore_errors=True)
    results.rename(output / "results")
    publish_allure(run, output, allure_output)
    print(f"JMeter: {run / 'report/index.html'}\nJMeter по операциям: {run / 'operations'}")
    print(f"Allure прогона: {run / 'allure-report/index.html'}\nПоследний Allure: {allure_output / 'report/index.html'}")
    return jmeter_exit or (2 if broken else 0)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run", type=Path)
    parser.add_argument("--allure-output", type=Path, default=ALLURE_OUTPUT)
    parser.add_argument("--jmeter-exit-code", type=int)
    args = parser.parse_args()
    raise SystemExit(generate(args.run, args.allure_output, args.jmeter_exit_code))
