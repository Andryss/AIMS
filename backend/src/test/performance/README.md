# Тестирование производительности

Установить общие зависимости отчётов из `backend` (Python 3.11+).

```bash
python3 -m venv target/jmeter-venv
source target/jmeter-venv/bin/activate
python -m pip install -r src/test/scripts/jmeter/requirements.txt -r src/test/scripts/summary/requirements.txt
python -m playwright install chromium --only-shell
```

Для PDF нужен Arial, Liberation Sans или DejaVu Sans.

Запустить тесты и сформировать отчёты из `backend`

```bash
export AIMS_BASE_URL=http://test-host:8080
./src/test/performance/run.sh "$AIMS_BASE_URL"
```

Открыть сводный PDF последнего прогона или пересобрать его по сохранённым отчётам без запуска JMeter.

```bash
open target/custom-tests/performance-test/report/summary.pdf
python3 -B src/test/performance/generate_summary.py target/custom-tests/performance-test
```

Для выбранного прогона передайте `target/performance/<каталог-запуска>/allure-data`.
Перцентили P50, P90, P95 и P99 рассчитываются по успешным запросам из `measured.jtl` методом ближайшего ранга.
Строка «Все операции» учитывает общую выборку успешных запросов.
Максимальное время ответа учитывает все измерения. Лимиты берутся из `limits.properties`
прогона, для старых результатов — из текущего `performance.properties`.
Графики используют ряды P95 и P99 успешных ответов и число ответов по кодам из общего отчёта JMeter.

Открыть общий JMeter-отчёт и отчёт отдельной операции, указав каталог нужного запуска.

```bash
results='target/performance/<каталог-запуска>'
open "$results/report/index.html"
open "$results/operations/create-incident/report/index.html"
```

Открыть Allure с результатами и графиками в выполнении каждой операции.

```bash
open target/custom-tests/performance-test/report/index.html
```

Повторно сформировать JMeter-отчёты, Allure и PDF по JTL выбранного запуска.

```bash
python3 -B src/test/scripts/jmeter/report.py "$results" --type performance
open "$results/allure-report/index.html"
```

Сформировать и открыть общий Allure-отчёт всех видов тестирования.

```bash
bash src/test/scripts/report-all.sh
open target/custom-tests/all-tests/report/index.html
```

Открыть план в GUI и раскрыть дерево через **Options → Expand All**.

```bash
(
  cd src/test/performance
  jmeter -t performance.jmx -q ../scripts/jmeter/performance.properties "-Jperf.base_url=$AIMS_BASE_URL"
)
```
