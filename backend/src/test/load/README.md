# Нагрузочное тестирование

Выполняйте команды из `backend` для уже работающего [тестового стенда](../stand/README.md) с
[общим окружением для тестов](../../../README.md#python-для-тестов-и-отчётов).
Нужны `jmeter` и `allure` в `PATH`; `run.sh` использует локальную `.venv` автоматически.

Указать адрес стенда, настроить учётные данные ролей, число пользователей и длительность нагрузки.

```bash
${EDITOR:-vi} src/test/scripts/jmeter/load.properties
export AIMS_BASE_URL=http://127.0.0.1:18080
```

Параметры нагрузки можно переопределять из командной строки через `-J<имя>=<значение>`.
JMeter, Allure и PDF формируются автоматически.

```bash
./src/test/load/run.sh "$AIMS_BASE_URL"
```

Сохранить каталог запуска из строки `Results:`.

```bash
results='target/load/<каталог-запуска>'
```

При необходимости пересобрать JMeter, Allure и PDF по сохранённым JTL без повторного запуска нагрузки.

```bash
./src/test/load/run.sh report "$results"
```

Отчёты выбранного запуска.

```text
$results/report/index.html              — JMeter
$results/allure-report/index.html       — Allure
$results/allure-data/report/summary.pdf — PDF
```
