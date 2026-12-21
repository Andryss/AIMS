"""Build the functional test summary from a saved Allure report and JaCoCo XML."""

import argparse
import json
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
from summary.generate import feature_results, generate, read_allure


def coverage(element, kind):
    # JaCoCo writes aggregate counters directly under each report, package and class.
    counter = element.find(f"counter[@type='{kind}']")
    if counter is None:
        return 0, 0
    covered = int(counter.attrib["covered"])
    return covered, covered + int(counter.attrib["missed"])


def tested_packages(cases, report):
    # Functional tests live in the same packages as the code they exercise.
    # JaCoCo counts each package directly, excluding its subpackages.
    targets = {
        label["value"].rpartition(".")[0].replace(".", "/")
        for case in cases for label in case["labels"]
        if label["name"] == "testClass"
    }
    percentages = {}
    for element in report.findall("package"):
        name = element.attrib["name"]
        if name not in targets:
            continue
        covered, total = coverage(element, "LINE")
        if total:
            package = name.removeprefix("gov/mib/aims/backend/").replace("/", ".")
            percentages[package] = round(100 * covered / total, 2)
    return dict(sorted(percentages.items(), key=lambda item: (-item[1], item[0])))


def build_sections(cases, timing, xml):
    results = feature_results(cases)
    if not xml.is_file():
        return [results, {"type": "text", "title": "Покрытие кода", "text": "Отчёт JaCoCo отсутствует."}]

    report = ET.parse(xml).getroot()
    sessions = report.findall("sessioninfo")
    if sessions and not any(int(s.attrib["start"]) <= timing["stop"] and
                            int(s.attrib["dump"]) >= timing["start"] for s in sessions):
        raise ValueError("Время сбора покрытия JaCoCo не совпадает с прогоном Allure")

    sections = []
    for kind, label in (("LINE", "строк"), ("BRANCH", "ветвлений"),
                        ("METHOD", "методов"), ("CLASS", "классов")):
        covered, total = coverage(report, kind)
        if total:
            sections.append({
                "type": "progress", "title": f"Покрытие {label}",
                "value": covered, "total": total,
            })
    sections.append(results)
    packages = tested_packages(cases, report)
    if packages:
        sections.append({
            "type": "chart", "chart": "bar", "title": "Покрытие строк по пакетам с функциональными тестами",
            "unit": " %", "maximum": 100, "data": packages, "widths": [0.48, 0.35, 0.17],
        })
    return sections


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Каталог прогона с report/index.html и coverage/jacoco.xml")
    output = parser.parse_args().output
    widgets, env, cases = read_allure(output / "report/index.html")
    if len(cases) != widgets["summary"]["statistic"]["total"]:
        raise ValueError("Число функциональных сценариев расходится с итогами Allure")
    blocks = {
        "title": "Функциональное тестирование",
        "runId": env.get("Run.id"),
        "sections": build_sections(cases, widgets["summary"]["time"], output / "coverage/jacoco.xml"),
    }
    summary = output / "summary/summary.json"
    summary.parent.mkdir(parents=True, exist_ok=True)
    summary.write_text(json.dumps(blocks, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    generate(widgets, env, summary, output / "report/summary.pdf")
