"""Capture charts already drawn by JMeter's HTML dashboard for Allure."""

import json

PERFORMANCE_GRAPHS = (
    ("OverTime.html", "responseTimesOverTime", "flotResponseTimesOverTime", "bodyResponseTimeOverTime", "response-times.png"),
    ("OverTime.html", "responseTimePercentilesOverTime", "flotResponseTimePercentilesOverTime", "bodyResponseTimePercentilesOverTime", "percentiles.png"),
    ("Throughput.html", "codesPerSecond", "flotCodesPerSecond", "bodyCodesPerSecond", "response-codes.png"),
)


LOAD_GRAPHS = (
    PERFORMANCE_GRAPHS[0],
    PERFORMANCE_GRAPHS[2],
    ("OverTime.html", "activeThreadsOverTime", "flotActiveThreadsOverTime", "bodyActiveThreadsOverTime", "active-threads.png"),
    ("Throughput.html", "transactionsPerSecond", "flotTransactionsPerSecond", "bodyTransactionsPerSecond", "transactions.png"),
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


def export_charts(report, report_type):
    """Accept a dashboard directory and report type (performance, load or stress).

    The directory must contain index.html, statistics.json, and content/.
    Save PNGs to report.parent / "charts" and return (title, PNG path) pairs.
    Performance includes the statistics table and percentiles; load replaces
    those with active threads and transactions per second.
    """
    graphs = {"performance": PERFORMANCE_GRAPHS, "load": LOAD_GRAPHS,
              "stress": LOAD_GRAPHS + (PERFORMANCE_GRAPHS[1],)}[report_type]
    try:
        from playwright.sync_api import Error, sync_playwright
    except ImportError as error:
        raise RuntimeError('Для экспорта графиков установите зависимости src/test/scripts/jmeter/requirements.txt.') from error
    report = report.resolve()
    directory = report.parent / "charts"
    directory.mkdir(exist_ok=True)
    local = report.as_uri() + "/"
    totals = json.loads((report / "statistics.json").read_text(encoding="utf-8"))["Total"]
    all_failed = totals["sampleCount"] == totals["errorCount"]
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
                artifacts = []
                if report_type == "performance":
                    path = directory / "statistics.png"
                    page.locator("#statisticsTable").screenshot(path=str(path))
                    artifacts.append(("Statistics", path))
                current = None
                for filename, panel, graph, body, image in graphs:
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
