# Тестирование производительности

Установить зависимости экспорта графиков из `backend` (Python 3.11+).

```bash
python3 -m venv target/performance-venv
source target/performance-venv/bin/activate
python -m pip install -r src/test/performance/requirements.txt
python -m playwright install chromium --only-shell
```

Запустить тесты и сформировать отчёты из `backend` (нужны JDK 17, JMeter 5.6.3, Allure CLI 2.46.2 в `PATH` и подготовленный стенд).

```bash
export AIMS_BASE_URL=http://test-host:8080
./src/test/performance/run.sh "$AIMS_BASE_URL"
```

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

Повторно сформировать JMeter-отчёты и Allure по JTL выбранного запуска.

```bash
python3 -B src/test/performance/scripts/reporting.py "$results"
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
  jmeter -t performance.jmx -q config/performance.properties "-Jperf.base_url=$AIMS_BASE_URL"
)
```
