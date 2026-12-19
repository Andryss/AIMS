"""Build the volume Allure and PDF reports from a completed run directory."""

import argparse
import hashlib
import shutil
import subprocess
import sys
import uuid
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE.parent / "scripts/jmeter"), str(HERE)]
from report import ALLURE_OUTPUT, publish_allure, write_json
from volume_data import MAX_BYTES_PER_INCIDENT, volume_summary
from generate_summary import generate_pdf


def volume_chart(snapshots, values, title, color):
    """Plot growth from the baseline against the number of new incidents."""
    measurements = {}
    if snapshots:
        baseline = snapshots[0]["incidents"]
        for point, value in zip(snapshots, values):
            count = point["incidents"] - baseline
            measurements[count] = value - values[0]
    points = sorted(measurements.items())
    lower = min(0, min(measurements.values(), default=0))
    upper = max(0, max(measurements.values(), default=0))
    extent = max(abs(lower), abs(upper))
    divisor, unit = 1, "Б"
    for candidate in ("КиБ", "МиБ", "ГиБ", "ТиБ"):
        if extent < divisor * 1024:
            break
        divisor, unit = divisor * 1024, candidate
    x_min, x_max = min(0, min(measurements, default=0)), max(1, max(measurements, default=0))

    def x_position(value):
        return 95 + (value - x_min) / (x_max - x_min) * 835

    def y_position(value):
        return 325 - (value - lower) / (upper - lower or 1) * 225

    svg = ['<svg xmlns="http://www.w3.org/2000/svg" width="1000" height="420" viewBox="0 0 1000 420">',
           '<rect width="1000" height="420" fill="white"/><g font-family="sans-serif" font-size="14" fill="#334155">',
           f'<text x="95" y="36" font-size="22" font-weight="600">{title}</text>',
           f'<text x="26" y="78">Прирост, {unit}</text>']
    if values:
        svg.append(f'<text x="95" y="62">До: {format_bytes(values[0])}; после: {format_bytes(values[-1])}</text>')
    for tick in range(5):
        value = lower + (upper - lower or 1) * tick / 4
        y = y_position(value)
        label = f"{value / divisor:.2f}".rstrip("0").rstrip(".").replace(".", ",")
        svg.append(f'<path d="M95 {y:.1f}H930" stroke="#e2e8f0"/>')
        svg.append(f'<text x="80" y="{y + 5:.1f}" text-anchor="end">{label}</text>')
    svg.append('<path d="M95 100V325H930" fill="none" stroke="#94a3b8"/>')
    ticks = points if len(points) <= 8 else [points[i * (len(points) - 1) // 5] for i in range(6)]
    for count, _ in ticks:
        x = x_position(count)
        svg.append(f'<text x="{x:.1f}" y="350" text-anchor="middle">{count}</text>')
    coordinates = " ".join(f"{x_position(count):.1f},{y_position(value):.1f}" for count, value in points)
    svg.append(f'<polyline points="{coordinates}" fill="none" stroke="{color}" stroke-width="3"/>')
    for count, value in points:
        svg.append(f'<circle cx="{x_position(count):.1f}" cy="{y_position(value):.1f}" r="5" fill="{color}">'
                   f'<title>Инцидентов: {count}; прирост: {format_bytes(value)}</title></circle>')
    if points:
        count, value = points[-1]
        svg.append(f'<text x="{x_position(count) - 12:.1f}" y="{y_position(value) - 14:.1f}" '
                   f'text-anchor="end" fill="{color}" font-weight="600">{format_bytes(value)}</text>')
    else:
        svg.append('<text x="500" y="215" text-anchor="middle">Нет замеров</text>')
    svg.append('<text x="512" y="395" text-anchor="middle">Создано инцидентов с начала прогона</text>')
    return "".join(svg) + '</g></svg>'


def format_bytes(value):
    if value is None:
        return "не определено"
    for unit in ("Б", "КиБ", "МиБ", "ГиБ", "ТиБ"):
        if abs(value) < 1024 or unit == "ТиБ":
            number = f"{value:.2f}".rstrip("0").rstrip(".").replace(".", ",")
            return f"{number} {unit}"
        value /= 1024


def generate_volume(run, allure_output):
    run = Path(run).resolve()
    summary = volume_summary(run)
    delta = summary["delta"]
    output = run / "allure-data"
    results = output / "results"
    shutil.rmtree(results, ignore_errors=True)
    results.mkdir(parents=True)

    charts = []
    snapshots = summary["snapshots"]
    for title, color, values in (
            ("Рост всей БД", "#2563eb", [point["database_bytes"] for point in snapshots]),
            ("Рост директории с файлами", "#059669", [point["storage_bytes"] for point in snapshots])):
        filename = f"{uuid.uuid4()}-attachment.svg"
        (results / filename).write_text(volume_chart(snapshots, values, title, color), encoding="utf-8")
        charts.append({"name": title, "source": filename, "type": "image/svg+xml"})

    completed = summary["created"]
    description = [f"Создано **{completed}** инцидентов"]
    for title, key in (("Вся БД", "database_bytes"), ("Вся директория с файлами", "storage_bytes"),
                       ("Итого (БД + файлы)", "total_bytes")):
        growth = delta.get(key)
        if summary["bytes_per_incident"] is not None:
            calculation = f"{format_bytes(growth)} / {completed} = **{format_bytes(growth / completed)} на инцидент**."
        else:
            calculation = f"Прирост: {format_bytes(growth)}; расход не определён из-за неполного прогона."
        description.append(f"**{title}:** {calculation}")
    if summary["bytes_per_incident"] is None:
        verdict = "не проверен: неполный или некорректный прогон"
    else:
        verdict = "выполнен" if summary["bytes_per_incident"] <= MAX_BYTES_PER_INCIDENT else "не выполнен"
    capacity = f"Лимит расхода не более **80 МБ** на каждый инцидент — **{verdict}**."
    description.append(capacity)

    status = summary["status"]
    identity = hashlib.sha256(b"volume:scenario").hexdigest()
    case = dict(uuid=str(uuid.uuid5(uuid.NAMESPACE_URL, f"volume:{run}:scenario")), historyId=identity,
                testCaseId=identity, fullName="volume.scenario", name="Накопление и сохранность данных",
                description="\n\n<br>\n\n".join(description), status=status, stage="finished",
                start=summary["start"], stop=summary["stop"],
                labels=[{"name": "parentSuite", "value": "Объемное тестирование"},
                        {"name": "framework", "value": "JMeter"}, {"name": "package", "value": "volume"}],
                attachments=charts)
    if summary["issues"]:
        case["statusDetails"] = {"message": "\n".join(summary["issues"])}
    write_json(results / f"{case['uuid']}-result.json", case)
    publish_allure(run, output, Path(allure_output).absolute())
    generate_pdf(output, summary)
    print(f"Allure: {Path(allure_output) / 'report/index.html'}")
    print(f"Сводный отчёт: {output / 'report/summary.pdf'}")
    return {"passed": 0, "failed": 1, "broken": 2}[summary["status"]]


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run", type=Path, help="Run directory containing raw.jtl and jmeter.exit")
    parser.add_argument("--allure-output", type=Path, default=ALLURE_OUTPUT / "volume-test",
                        help="Link to the latest volume Allure and PDF reports")
    args = parser.parse_args()
    try:
        code = generate_volume(args.run, args.allure_output)
    except (OSError, ValueError, TypeError, KeyError, subprocess.SubprocessError) as error:
        print(f"Не удалось сформировать объёмный отчёт: {error}", file=sys.stderr)
        code = 2
    raise SystemExit(code)
