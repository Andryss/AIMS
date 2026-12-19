"""Build the static analysis summary from the Semgrep Allure report."""

import argparse
import json
import sys
from collections import Counter, defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
from summary.generate import format_seconds, generate, read_allure


SEVERITIES = {"critical": "Высокий", "normal": "Средний", "minor": "Низкий"}
RULE_GROUPS = {
    "Hard-coded Secrets": "Пароли, ключи и токены в исходном коде",
    "Cryptographic Issues": "Ошибки применения криптографии",
    "Mishandled Sensitive Information": "Обработка конфиденциальных данных",
    "SQL Injection": "SQL-инъекции",
    "XML Injection": "XML-инъекции",
    "Code Injection": "Внедрение кода",
    "Improper Authentication": "Ошибки аутентификации",
    "Cross-Site-Scripting (XSS)": "Межсайтовый скриптинг (XSS)",
    "Insecure Deserialization": "Небезопасная десериализация",
    "Command Injection": "Внедрение системных команд",
    "Insecure Hashing Algorithm": "Небезопасные алгоритмы хеширования",
    "Improper Validation": "Ошибки проверки входных данных",
    "Improper Authorization": "Ошибки проверки прав доступа",
    "Path Traversal": "Выход за пределы разрешённого каталога",
    "LDAP Injection": "LDAP-инъекции",
    "Cookie Security": "Безопасность файлов cookie",
    "Open Redirect": "Перенаправление на произвольный адрес",
    "Cross-Site Request Forgery (CSRF)": "Подделка межсайтовых запросов (CSRF)",
    "Server-Side Request Forgery (SSRF)": "Подделка запросов со стороны сервера (SSRF)",
    "XPath Injection": "XPath-инъекции",
    "Other": "Прочие проверки",
}


def rule_group(labels):
    # Keep multi-class rules in a single row so totals count each rule once.
    classes = {p["value"].strip() for p in labels if p["name"] == "story" and p["value"].strip()}
    return ", ".join(sorted(RULE_GROUPS.get(key, key) for key in classes)) or "Без категории"


def rule_groups_table(groups, group_findings):
    def row(name, counts, findings):
        return [name, counts.total(), *[counts[level] for level in SEVERITIES], findings]

    ordered = sorted(groups, key=lambda name: (-group_findings[name], -groups[name].total(), name))
    rows = [row(name, groups[name], group_findings[name]) for name in ordered]
    rows.append(row("Всего", sum(groups.values(), Counter()), group_findings.total()))
    return {
        "type": "table", "title": "Правила по группам и уровню важности", "repeatTitle": True,
        "columns": ["Группа правил", "Всего", *SEVERITIES.values(), "Находок"],
        "widths": [238, 45, 59, 59, 53, 57], "highlightColumns": [1], "cellPadding": 4,
        "rows": rows, "totalRow": True, "verticalPadding": 3,
    }


def build_summary(widgets, env, cases):
    scans = [case for case in cases if case.get("fullName") == "semgrep.execution"]
    if len(scans) != 1:
        raise ValueError("В отчёте Allure ожидается один запуск Semgrep")
    scan = scans[0]
    params = {p["name"]: p["value"] for p in scan["parameters"]}
    title = "Semgrep"
    if params.get("Semgrep") and params["Semgrep"] != "Не определена":
        title += " " + params["Semgrep"]

    groups = defaultdict(Counter)
    group_findings = Counter()
    complete = scan["status"] == "passed" and int(params["Пропущено правил"]) == 0
    for case in cases:
        if not case.get("fullName", "").startswith("semgrep.rule."):
            continue
        labels = {p["name"]: p["value"] for p in case["labels"]}
        level = labels.get("severity", "unknown")
        if level not in SEVERITIES or case["status"] not in ("passed", "failed"):
            complete = False
        group = rule_group(case["labels"])
        groups[group][level] += 1
        if case["status"] == "failed":
            # The Semgrep Allure exporter writes one failed step per finding.
            count = sum(step["status"] == "failed" for step in case.get("testStage", {}).get("steps", []))
            group_findings[group] += count

    rule_count = sum(counts.total() for counts in groups.values())
    if rule_count != int(params["Выполнено правил"]) or group_findings.total() != int(params["Находок"]):
        complete = False
    sections = []
    if not complete:
        sections.append({"type": "text", "text": "Результаты статического анализа неполные."})
    elif groups:
        sections.append(rule_groups_table(groups, group_findings))
    return {
        "title": "Тестирование безопасности (статический анализ)",
        "runId": env.get("Run.id"),
        "metrics": {"type": "metrics", "title": title, "items": [
            {"title": "Проверено файлов", "value": params["Проверено файлов"]},
            {"title": "Выполнено правил", "value": params["Выполнено правил"]},
            {"title": "Пропущено правил", "value": params["Пропущено правил"]},
            {"title": "Находки", "value": params["Находок"] if complete or int(params["Находок"]) else "—"},
            {"title": "Время анализа", "value": format_seconds(widgets["summary"]["time"]["duration"])},
        ]},
        "sections": sections,
    }


def main(output):
    widgets, env, cases = read_allure(output / "report/index.html")
    blocks = build_summary(widgets, env, cases)
    path = output / "summary/summary.json"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(blocks, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    generate(widgets, env, path, output / "report/summary.pdf")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Каталог прогона с report/index.html")
    main(parser.parse_args().output)
