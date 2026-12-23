# Стрессовое тестирование

Выполнять команды из `backend` с [общим окружением для тестов](../../../README.md#python-для-тестов-и-отчётов).

Перед каждым прогоном восстановить БД и перезапустить backend с отключённым
демозаполнением по [инструкции стенда](../performance/fixtures/databases/README.md):
`full.dump` для поиска порога, `small.dump` для удержания нагрузки.

Использовать один файл `src/test/scripts/jmeter/stress.properties` для обоих
прогонов. Настроить учётные данные и следующие параметры; для удержания уменьшить
число пользователей каждой роли в 2,5 раза, сохранив все восемь ролей.

| Параметр | Порог отказа | Удержание нагрузки |
| --- | --- | --- |
| Сумма `stress.*.users` | 5000 | 2000 |
| `stress.ramp_seconds` | 300 | 30 |
| `stress.hold_seconds` | 300 | 300 |

Указать адрес стенда, настроить первый режим и запустить поиск порога отказа.
Сохранить каталог из строки `Results:` в `threshold`.

```bash
export AIMS_BASE_URL=http://127.0.0.1:8080
${EDITOR:-vi} src/test/scripts/jmeter/stress.properties
curl --fail "$AIMS_BASE_URL/actuator/health"
./src/test/stress/run.sh "$AIMS_BASE_URL"
threshold='target/stress/<первый-прогон>'
```

Заново подготовить стенд, в том же файле задать второй режим и запустить удержание.
Сохранить его каталог в `hold`. При коде завершения `1` перейти к отчётам с ошибками
запросов; оба прогона останавливаются при первой ошибке.

```bash
${EDITOR:-vi} src/test/scripts/jmeter/stress.properties
curl --fail "$AIMS_BASE_URL/actuator/health"
./src/test/stress/run.sh "$AIMS_BASE_URL"
hold='target/stress/<второй-прогон>'
```

Объединить отчёты: сначала передать поиск порога, затем удержание нагрузки.

```bash
./src/test/stress/run.sh report "$threshold" "$hold"
```

Указать каталог из строки `Results:` и открыть отчёты.

```bash
results='target/stress/<объединённый-отчёт>'
open "$results/runs/threshold/report/index.html"
open "$results/runs/hold/report/index.html"
open "$results/allure-report/index.html"
open "$results/allure-data/report/summary.pdf"
```

Для пересборки без запуска нагрузки передать один каталог объединённого отчёта
или отдельного прогона.

```bash
./src/test/stress/run.sh report "$results"
```
