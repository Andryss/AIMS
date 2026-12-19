# Нагрузочное тестирование

Установить общие зависимости отчётов из `backend` (Python 3.11+).

```bash
python3 -m venv target/jmeter-venv
source target/jmeter-venv/bin/activate
python -m pip install -r src/test/scripts/jmeter/requirements.txt -r src/test/scripts/summary/requirements.txt
python -m playwright install chromium --only-shell
```

Настроить стенд, учётные данные ролей и число потоков.

```bash
${EDITOR:-vi} src/test/scripts/jmeter/load.properties
```

Запустить нагрузку и сформировать отчёты из `backend`.

```bash
export AIMS_BASE_URL=http://test-host:8080
./src/test/load/run.sh "$AIMS_BASE_URL"
```

Выполнить короткий прогон с настроенным числом пользователей.

```bash
./src/test/load/run.sh "$AIMS_BASE_URL" \
  -Jload.ramp_seconds=5 -Jload.warmup_seconds=10 -Jload.runtime_seconds=60
```

Открыть сводный PDF последнего прогона.

```bash
open target/custom-tests/load-test/report/summary.pdf
```

Пересобрать сводный PDF без повторного запуска нагрузки.

```bash
python3 -B src/test/load/generate_summary.py target/custom-tests/load-test
```

Для выбранного прогона замените `target/custom-tests/load-test` на `target/load/<каталог-запуска>/allure-data`.

Открыть общий JMeter-отчёт и графики конкретной роли.

```bash
results='target/load/<каталог-запуска>'
open "$results/report/index.html"
open "$results/roles/operator/report/index.html"
```

Открыть Allure с четырьмя графиками в тесте каждой роли.

```bash
open target/custom-tests/load-test/report/index.html
```

Повторно сформировать JMeter, Allure и PDF по JTL выбранного запуска.

```bash
python3 -B src/test/scripts/jmeter/report.py "$results" --type load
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
  cd src/test/load
  jmeter -t load.jmx -q ../scripts/jmeter/load.properties "-Jload.base_url=$AIMS_BASE_URL"
)
```
