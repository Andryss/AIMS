"""Export the actual JMeter dashboard charts for inline Allure attachments."""

import json

from playwright.sync_api import Error, sync_playwright


GRAPHS = (
    ("OverTime.html", "responseTimesOverTime", "flotResponseTimesOverTime", "bodyResponseTimeOverTime", "response-times.png"),
    ("OverTime.html", "responseTimePercentilesOverTime", "flotResponseTimePercentilesOverTime", "bodyResponseTimePercentilesOverTime", "percentiles.png"),
    ("Throughput.html", "codesPerSecond", "flotCodesPerSecond", "bodyCodesPerSecond", "response-codes.png"),
)


def export_graph(page, panel, graph, body, path, allow_empty=False):
    title = page.locator(f"#{panel} .span-title").first.inner_text().strip()
    if not page.locator("#" + body).is_visible():
        page.locator(f"#{panel} .span-title").first.click()
    page.wait_for_function("""id => {
        const plot = window.jQuery('#' + id).data('plot');
        return plot && plot.getCanvas().width > 0 && plot.getCanvas().height > 0;
    }""", arg=graph)
    counts = page.evaluate("id => jQuery('#' + id).data('plot').getData().map(series => series.data.length)", graph)
    if not any(counts) and not allow_empty:
        raise ValueError(f"В графике JMeter {title} нет точек.")
    page.locator("#" + body).screenshot(path=str(path), animations="disabled")
    return title, path


def export_charts(report):
    report = report.resolve()
    directory = report.parent / "charts"
    directory.mkdir(exist_ok=True)
    local = report.as_uri() + "/"
    statistics = json.loads((report / "statistics.json").read_text(encoding="utf-8"))["Total"]
    all_failed = statistics["sampleCount"] == statistics["errorCount"]
    try:
        with sync_playwright() as playwright:
            browser = playwright.chromium.launch()
            try:
                page = browser.new_page(viewport={"width": 1600, "height": 1000}, device_scale_factor=2)
                page.set_default_timeout(10000)
                page.route("**/*", lambda route: route.continue_()
                           if route.request.url.startswith(local) else route.abort())
                page.goto(local + "index.html")
                page.locator("#statisticsTable tbody tr").first.wait_for()
                path = directory / "statistics.png"
                page.locator("#statisticsTable").screenshot(path=str(path))
                artifacts = [("Statistics", path)]
                current = None
                for filename, panel, graph, body, image in GRAPHS:
                    if filename != current:
                        page.goto(local + "content/pages/" + filename)
                        current = filename
                    artifacts.append(export_graph(page, panel, graph, body, directory / image,
                                                  allow_empty=all_failed and graph == "flotResponseTimePercentilesOverTime"))
                return artifacts
            finally:
                browser.close()
    except Error as error:
        raise RuntimeError(f"Не удалось экспортировать графики JMeter: {error}") from error
