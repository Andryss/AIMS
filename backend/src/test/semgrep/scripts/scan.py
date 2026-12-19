"""Один запуск Semgrep и точный список правил из его плана сканирования."""

import os
import shutil
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

from reporting import write_json, write_report


RULESETS = [
    "p/java", "p/secrets", "p/security-audit", "p/owasp-top-ten",
    "p/cwe-top-25", "p/default", "p/r2c-security-audit", "p/secure-defaults",
]


def scan(configs, targets, artifacts):
    # API планировщика привязан к версии в src/test/requirements.txt. Он учитывает язык,
    # .semgrepignore и paths.include/exclude самого правила.
    from semgrep.constants import OutputFormat
    from semgrep.core_runner import CoreRunner
    from semgrep.error import SemgrepError
    from semgrep.metrics import MetricsState
    from semgrep.output import OutputHandler, OutputSettings
    from semgrep.run_scan import run_scan
    from semgrep.state import get_state
    from semgrep.types import TargetInfoAccumulator

    get_state().metrics.configure(MetricsState.OFF)
    handler = OutputHandler(OutputSettings(
        outputs={
            str(artifacts / "semgrep.json"): OutputFormat.JSON,
            str(artifacts / "semgrep.sarif"): OutputFormat.SARIF,
        },
        error_on_findings=True,
        strict=True,
    ))
    try:
        result = run_scan(
            output_handler=handler,
            scanning_roots=targets,
            config_strs=configs,
            pattern=None,
            lang=None,
            strict=True,
            no_rewrite_rule_ids=True,
            optimizations="all",
            timeout=5,
            timeout_threshold=3,
            max_target_bytes=1000000,
        )
    except SemgrepError as error:
        handler.handle_semgrep_errors([error])
        try:
            handler.output({}, all_targets_acc=TargetInfoAccumulator(), filtered_rules=[])
        except SemgrepError:
            pass
        return [], int(error.code)
    (matches, errors, _, targeting, rules, profiler, extra, severities,
     _, _, rule_count, missed_count, subprojects, _, _) = result

    plan = CoreRunner.plan_core_run(rules, targeting.target_manager, subprojects)
    targets_by_rule = {}
    for task in plan.target_mappings:
        for index in task.rule_nums:
            targets_by_rule.setdefault(index, set()).add(task.path)
    executed = []
    for index, files in targets_by_rule.items():
        rule = plan.rules[index]
        executed.append({
            "id": rule.id,
            "message": rule.message,
            "severity": rule._raw.get("severity", "WARNING"),
            "metadata": rule.metadata,
            "file_count": len(files),
            "languages": rule._raw["languages"],
            "paths": rule._raw.get("paths", {}),
        })
    if len(executed) != rule_count:
        raise RuntimeError("Список выполненных правил не совпадает с результатом Semgrep")
    planned_ids = {rule["id"] for rule in executed}
    skipped = [item.to_json() for item in extra.core.skipped_rules
               if item.rule_id.value in planned_ids]
    if skipped:
        write_json(artifacts / "skipped-rules.json", skipped)
        skipped_ids = {item["rule_id"] for item in skipped}
        executed = [rule for rule in executed if rule["id"] not in skipped_ids]
    write_json(artifacts / "executed-rules.json", executed)

    handler.handle_semgrep_errors(errors)
    exit_code = 0
    try:
        handler.output(
            matches.kept,
            all_targets_acc=extra.all_targets,
            filtered_rules=rules,
            ignore_log=targeting,
            profiler=profiler,
            extra=extra,
            severities=severities,
            executed_rule_count=rule_count,
            missed_rule_count=missed_count,
            all_subprojects=subprojects,
        )
    except SemgrepError as error:
        exit_code = int(error.code)
    return executed, exit_code


def main():
    backend = Path(__file__).resolve().parents[4]
    os.chdir(backend.parent)
    output = backend / "target/custom-tests/semgrep-test"
    for name in ["artifacts", "results", "report", "summary"]:
        directory = output / name
        if directory.exists():
            shutil.rmtree(directory)
    artifacts = output / "artifacts"
    artifacts.mkdir(parents=True)
    version = ET.parse(backend / "pom.xml").getroot().findtext("{*}version")
    environment = [f"Application.version={version}"]
    revision = subprocess.run(["git", "rev-parse", "HEAD"], capture_output=True, text=True)
    if revision.returncode == 0:
        environment.append(f"Git.commit={revision.stdout.strip()}")
    started = int(time.time() * 1000)
    rules, exit_code, error = [], 2, ""
    try:
        rules, exit_code = scan(RULESETS, ["backend/src/main/java"], artifacts)
    except Exception as exception:
        exit_code = int(getattr(exception, "code", 2))
        error = f"{type(exception).__name__}: {exception}"
    stopped = int(time.time() * 1000)
    exit_code = write_report(output, rules, exit_code, error, started, stopped)
    (output / "results/environment.properties").write_text("\n".join(environment) + "\n", encoding="utf-8")
    report_exit = subprocess.call(["bash", str(backend / "src/test/scripts/report.sh"), str(output)])
    if report_exit == 0:
        report_exit = subprocess.call([sys.executable, "-B", str(backend / "src/test/semgrep/generate_summary.py"),
                                       str(output)])
    return exit_code or report_exit


if __name__ == "__main__":
    sys.exit(main())
