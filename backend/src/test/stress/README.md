# Стрессовое тестирование

Установить общие зависимости отчётов из `backend` (Python 3.11+).

```bash
python3 -m venv target/jmeter-venv
source target/jmeter-venv/bin/activate
python -m pip install -r src/test/scripts/jmeter/requirements.txt -r src/test/scripts/summary/requirements.txt
python -m playwright install chromium --only-shell
```

Настроить стенд, учётные данные ролей, максимальное число пользователей и время разгона и удержания нагрузки.

```bash
${EDITOR:-vi} src/test/scripts/jmeter/stress.properties
```

Запустить тест и сформировать отчёты из `backend`.

```bash
export AIMS_BASE_URL=http://test-host:8080
./src/test/stress/run.sh "$AIMS_BASE_URL"
```

Выполнить короткий прогон с настроенным числом пользователей.

```bash
./src/test/stress/run.sh "$AIMS_BASE_URL" \
  -Jstress.ramp_seconds=60 -Jstress.hold_seconds=10
```

Открыть сводный PDF последнего прогона.

```bash
open target/custom-tests/stress-test/report/summary.pdf
```

Пересобрать сводный PDF без повторного запуска теста.

```bash
python3 -B src/test/stress/generate_summary.py target/custom-tests/stress-test
```

Для выбранного прогона замените `target/custom-tests/stress-test` на `target/stress/<каталог-запуска>/allure-data`.

Открыть общий JMeter-отчёт и графики конкретной роли.

```bash
results='target/stress/<каталог-запуска>'
open "$results/report/index.html"
open "$results/roles/operator/report/index.html"
```

Открыть Allure с графиками в тесте каждой роли.

```bash
open target/custom-tests/stress-test/report/index.html
```

Повторно сформировать отчёты JMeter, Allure и сводный PDF по JTL выбранного запуска.

```bash
python3 -B src/test/scripts/jmeter/report.py "$results" --type stress
open "$results/allure-report/index.html"
```

Сформировать и открыть общий Allure всех видов тестирования.

```bash
bash src/test/scripts/report-all.sh
open target/custom-tests/all-tests/report/index.html
```

Открыть план в GUI и раскрыть дерево через **Options → Expand All**.

```bash
(
  cd src/test/stress
  jmeter -t stress.jmx -q ../scripts/jmeter/stress.properties "-Jstress.base_url=$AIMS_BASE_URL"
)
```
