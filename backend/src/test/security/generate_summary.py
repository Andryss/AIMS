"""Build the API access summary from Allure and OpenAPI."""

import argparse
import json
import re
import subprocess
import sys
from collections import defaultdict
from functools import cache
from pathlib import Path

import yaml

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
from summary.generate import generate, read_allure


ROOT = Path(__file__).resolve().parents[4]
API = Path("backend/src/main/resources/api")
METHODS = {"get", "put", "post", "delete", "options", "head", "patch", "trace"}
ROLES = {
    "ADMIN": "Администратор", "OPERATOR": "Оператор", "ANALYST": "Аналитик",
    "AGENT": "Оперативный агент", "STOREKEEPER": "Завхоз", "TENDER_MANAGER": "Менеджер закупок",
    "MANAGEMENT": "Руководство", "PRISON_GUARD": "Тюремный надзиратель",
    "CLEANER": "Специалист по прикрытию", "ANONYMOUS": "Без авторизации",
}
SCENARIOS = {
    "Вход с корректными учётными данными": "Вход с верными данными",
    "Создание инцидента с вложением": "Создание инцидента с вложением",
    "Изменение инцидента в статусе DRAFT": "Изменение черновика",
    "Передача инцидента DRAFT на анализ": "Передача черновика на анализ",
    "Загрузка PNG-файла": "Загрузка PNG-файла",
}
LEGEND = {
    "allow": ("2xx", "Доступ разрешён"),
    "denied": ("403", "Недостаточно прав"),
    "login": ("401", "Требуется вход"),
    "other": ("Код", "Ожидаемый ответ"),
    "mismatch": ("!", "Расхождение"),
    "missing": ("—", "Нет результата"),
}


def api_operations(revision):
    """Count method and path pairs in the specification of the tested revision."""
    if revision and not re.fullmatch(r"[0-9a-f]{7,40}", revision):
        raise ValueError("Некорректный коммит в Allure")

    @cache
    def document(name):
        path = API / name
        if revision:
            source = subprocess.check_output(["git", "show", f"{revision}:{path.as_posix()}"],
                                             cwd=ROOT, encoding="utf-8")
        else:
            source = (ROOT / path).read_text(encoding="utf-8")
        return yaml.safe_load(source)

    operations = set()
    for path, item in document("api.yaml")["paths"].items():
        if "$ref" in item:
            # The AIMS contract splits path items into local domain files.
            ref = re.fullmatch(r"(?:\./)?(domains/[\w-]+\.yaml)#/pathItems/([\w-]+)", item["$ref"])
            if not ref:
                raise ValueError(f"Неизвестный формат ссылки OpenAPI для {path}")
            item = document(ref[1])["pathItems"][ref[2]]
        operations.update((method.upper(), path) for method in METHODS.intersection(item))
    if not operations:
        raise ValueError("В спецификации OpenAPI нет операций")
    return operations


def http_codes(case):
    # Only the final assertion concerns the request under test. Login and setup have their own responses.
    for step in case.get("testStage", {}).get("steps", []):
        if step["name"] == "HTTP-код ответа":
            values = {p["name"]: str(p["value"]) for p in step.get("parameters", [])}
            return values.get("Ожидалось"), values.get("Получено")
    return None, None


def response_cell(case):
    expected, actual = http_codes(case)
    if case["status"] not in ("passed", "failed") or not expected or not actual:
        return ["—", "missing"]
    if actual != expected:
        return ["!" + actual, "mismatch"]
    if actual.startswith("2"):
        return [actual, "allow"]
    return [actual, {"403": "denied", "401": "login"}.get(actual, "other")]


def access_matrix(results):
    actors = {actor for row in results.values() for actor in row}
    ordered = [role for role in ROLES if role in actors] + sorted(actors - ROLES.keys())
    scenarios = [name for name in SCENARIOS if name in results] + sorted(results.keys() - SCENARIOS.keys())
    for start in range(0, len(ordered), 10):
        roles = ordered[start:start + 10]
        rows = [[SCENARIOS.get(name, name), *[results[name].get(role, ["—", "missing"]) for role in roles]]
                for name in scenarios]
        codes = defaultdict(set)
        for row in rows:
            for code, kind in row[1:]:
                codes[kind].add(code)
        legend = []
        for kind, (symbol, description) in LEGEND.items():
            if kind in codes:
                if kind in ("allow", "other") and len(codes[kind]) == 1:
                    symbol = next(iter(codes[kind]))
                legend.append([symbol, kind, description])
        yield {
            "type": "matrix", "title": "Доступ по операциям и ролям",
            "columns": ["Операция", *[ROLES.get(role, role) for role in roles]],
            "rows": rows, "legend": legend,
        }


def build_sections(cases, operations):
    covered, results = set(), defaultdict(dict)
    for case in cases:
        params = {p["name"]: p["value"] for p in case.get("parameters", [])}
        actor = params.get("Роль / аутентификация")
        if not actor:
            continue
        labels = {p["name"]: p["value"] for p in case.get("labels", [])}
        scenario = labels.get("story") or case["name"]
        if actor in results[scenario]:
            raise ValueError(f"Повторная проверка роли {actor} в сценарии {scenario}")
        cell = response_cell(case)
        results[scenario][actor] = cell
        if cell[1] != "missing":
            endpoint = (params["HTTP-метод"].upper(), params["URL"])
            if endpoint in operations:
                covered.add(endpoint)
    return [
        {"type": "progress", "title": "Покрытие операций API", "value": len(covered), "total": len(operations)},
        *access_matrix(results),
    ]


def main(output):
    widgets, env, cases = read_allure(output / "report/index.html")
    if len(cases) != widgets["summary"]["statistic"]["total"]:
        raise ValueError("Число проверок доступа расходится с итогами Allure")
    operations = api_operations(env.get("Git.commit"))
    blocks = {"title": "Тестирование безопасности (доступ к API)", "runId": env.get("Run.id"),
              "sections": build_sections(cases, operations)}
    path = output / "summary/summary.json"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(blocks, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    generate(widgets, env, path, output / "report/summary.pdf")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Каталог прогона с report/index.html")
    main(parser.parse_args().output)
