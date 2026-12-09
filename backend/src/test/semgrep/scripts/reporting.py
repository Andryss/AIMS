"""Преобразование результатов Semgrep в обычные Allure Results."""

import hashlib
import json
import shutil
import sys
import uuid
from collections import defaultdict


ALLURE_SEVERITY = {"ERROR": "critical", "WARNING": "normal", "INFO": "minor"}


def write_json(path, value):
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2), encoding="utf-8")


def read_json(path):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (ValueError, OSError) as error:
        raise ValueError(f"{path.name}: {error}") from error


def case(identity, name, status, description, started, stopped):
    stable_id = hashlib.sha256(f"semgrep:{identity}".encode()).hexdigest()
    return {
        "uuid": str(uuid.uuid4()),
        "historyId": stable_id,
        "testCaseId": stable_id,
        "fullName": f"semgrep.{identity}",
        "name": name,
        "status": status,
        "stage": "finished",
        "description": description,
        "start": started,
        "stop": stopped,
        "labels": [
            {"name": "parentSuite", "value": "Тестирование безопасности и прав доступа"},
            {"name": "suite", "value": "Semgrep"},
            {"name": "feature", "value": "Безопасность кода"},
            {"name": "package", "value": "semgrep"},
            {"name": "framework", "value": "Semgrep"},
        ],
    }


def attach_json(results, path, title):
    source = f"{uuid.uuid4()}-attachment{path.suffix}"
    shutil.copyfile(path, results / source)
    return {"name": title, "source": source, "type": "application/json"}


def parameter(name, value):
    # Это сведения о запуске, а не часть идентичности правила в истории.
    if isinstance(value, (dict, list, bool)) or value is None:
        value = json.dumps(value, ensure_ascii=False)
    return {"name": name, "value": str(value), "excluded": True}


def rule_parameters(rule):
    parameters = [parameter("id", rule["id"]), parameter("file_count", rule["file_count"])]
    if "languages" in rule:
        parameters.append(parameter("languages", rule["languages"]))
    for name in ["include", "exclude"]:
        if name in rule.get("paths", {}):
            parameters.append(parameter(f"paths.{name}", rule["paths"][name]))
    for name in ["cwe", "owasp", "confidence", "impact", "likelihood"]:
        if name in rule["metadata"]:
            parameters.append(parameter(f"metadata.{name}", rule["metadata"][name]))
    return parameters


def rule_description(rule):
    source = rule["metadata"].get("source")
    return f"<{source}>" if source else ""


def write_report(output, rules, exit_code, error, started, stopped):
    artifacts = output / "artifacts"
    results = output / "results"
    results.mkdir(parents=True)
    report = {}
    try:
        report = read_json(artifacts / "semgrep.json")
        sarif = read_json(artifacts / "semgrep.sarif")
        if not isinstance(sarif, dict) or not isinstance(sarif.get("runs"), list) or not sarif["runs"]:
            raise ValueError("semgrep.sarif: отсутствуют результаты")
    except ValueError as exception:
        error = error or str(exception)
    skipped_path = artifacts / "skipped-rules.json"
    skipped = read_json(skipped_path) if skipped_path.exists() else []
    errors = [item for item in report.get("errors", []) if item.get("level") != "info"]
    findings = [item for item in report.get("results", [])
                if not item.get("extra", {}).get("is_ignored", False)]
    scanned = report.get("paths", {}).get("scanned", [])
    if not error and (not report or not scanned or not rules):
        error = "Semgrep не подтвердил выполнение правил на исходных файлах"
    if not error and exit_code not in (0, 1):
        error = f"Semgrep завершился с кодом {exit_code}"
    if errors:
        error = json.dumps(errors, ensure_ascii=False, indent=2)
    if {item["check_id"] for item in findings} - {rule["id"] for rule in rules}:
        error = "В находках есть правило, отсутствующее в плане сканирования"
    scan_error = error or ("Движок пропустил правила:\n" + json.dumps(skipped, ensure_ascii=False, indent=2)
                           if skipped else "")
    if scan_error and exit_code == 0:
        exit_code = 2

    scan_case = case("execution", "Выполнение Semgrep", "broken" if scan_error else "passed",
                     "Запуск сканера и полнота результата анализа.", started, stopped)
    scan_case["parameters"] = [
        parameter("Semgrep", report.get("version", "Не определена")),
        parameter("Проверено файлов", len(scanned)),
        parameter("Выполнено правил", len(rules)),
        parameter("Пропущено правил", len(skipped)),
        parameter("Находок", len(findings)),
        parameter("Код завершения", exit_code),
    ]
    scan_case["attachments"] = []
    for name, title in [
        ("semgrep.json", "Semgrep JSON"),
        ("semgrep.sarif", "Semgrep SARIF"),
        ("executed-rules.json", "Выполненные правила"),
        ("skipped-rules.json", "Пропущенные правила"),
    ]:
        path = artifacts / name
        if path.exists():
            scan_case["attachments"].append(attach_json(results, path, title))
    if scan_error:
        scan_case["statusDetails"] = {"message": scan_error}
    write_json(results / f"{scan_case['uuid']}-result.json", scan_case)

    by_rule = defaultdict(list)
    for finding in findings:
        by_rule[finding["check_id"]].append(finding)
    for rule in sorted(rules, key=lambda item: item["id"]):
        matches = by_rule[rule["id"]]
        status = "failed" if matches else ("broken" if error else "passed")
        # Индивидуального времени правил Semgrep надёжно не предоставляет.
        # Вся измеренная длительность относится к служебному кейсу сканера.
        result = case(f"rule.{rule['id']}", rule["message"], status,
                      rule_description(rule), stopped, stopped)
        result["labels"].append({"name": "severity", "value": ALLURE_SEVERITY.get(rule["severity"], "normal")})
        result["parameters"] = rule_parameters(rule)
        for category in rule["metadata"].get("vulnerability_class", []):
            result["labels"].append({"name": "story", "value": category})
        result["steps"] = [
            {"name": f"{item['path']}:{item['start']['line']}", "status": "failed", "stage": "finished",
             "statusDetails": {"message": item["extra"]["message"]}}
            for item in matches
        ]
        if matches:
            result["statusDetails"] = {"message": f"Обнаружено проблем: {len(matches)}"}
            path = artifacts / f"{result['historyId']}-findings.json"
            write_json(path, matches)
            result["attachments"] = [attach_json(results, path, "Находки правила")]
        elif error:
            result["statusDetails"] = {"message": error}
        write_json(results / f"{result['uuid']}-result.json", result)

    print(f"Semgrep {report.get('version', '?')}: файлов {len(scanned)}, "
          f"правил {len(rules)}, находок {len(findings)}, код {exit_code}")
    for finding in findings:
        print(f"{finding['check_id']} {finding['path']}:{finding['start']['line']} — "
              f"{finding['extra']['message']}")
    if scan_error:
        print(scan_error, file=sys.stderr)
    return exit_code
