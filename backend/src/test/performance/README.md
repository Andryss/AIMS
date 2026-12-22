# Тестирование производительности

Выполнять команды из `backend` с [общим окружением для тестов](../../../README.md#python-для-тестов-и-отчётов); `run.sh` использует `.venv` автоматически.

Подготовить [отдельную БД и backend](fixtures/databases/README.md), затем настроить адрес стенда, учётные данные, время и число циклов.

```bash
export AIMS_BASE_URL=http://test-host:18080
${EDITOR:-vi} src/test/scripts/jmeter/performance.properties
```

Посмотреть доступные сценарии.

```bash
./src/test/performance/run.sh list
```

При необходимости открыть план в JMeter и раскрыть дерево через **Options → Expand All**.

```bash
(
  cd src/test/performance
  jmeter -t performance.jmx -q ../scripts/jmeter/performance.properties \
    "-Jperf.base_url=$AIMS_BASE_URL" '-Jperf.scenarios=get-incident'
)
```

Перед каждым сценарием вручную восстановить нужный дамп и перезапустить backend по [инструкции стенда](fixtures/databases/README.md), затем выполнить один сценарий; выбор дампа описан внизу.

```bash
./src/test/performance/run.sh "$AIMS_BASE_URL" list-incidents
```

Сохранить каталог из строки `Results:` каждого запуска: исходные JTL не перезаписываются, JMeter, Allure и PDF формируются автоматически.

```text
target/performance/<запуск>/scenarios/<сценарий>/ — отдельные JTL и лог JMeter
target/performance/<запуск>/ — общие JTL, настройки и отчёты
```

После всех сценариев объединить их каталоги из `Results:` в общий отчёт; команда с одним каталогом пересобирает его отчёты без повторного тестирования.

```bash
./src/test/performance/run.sh report 'target/performance/<запуск-1>' 'target/performance/<запуск-2>'
```

Открыть отчёты из каталога, указанного последней командой в `Results:`.

```bash
results='target/performance/<общий-запуск>'
open "$results/report/index.html"
open "$results/operations/create-incident/report/index.html"
open "$results/allure-report/index.html"
open "$results/allure-data/report/summary.pdf"
```

Методика тестирования: выполнять сценарии по одному; перед каждым останавливать backend, восстанавливать выбранный дамп и запускать backend с отключённым демозаполнением, чтобы сценарии не влияли друг на друга.

```text
Остановить backend (Ctrl+C) → восстановить дамп → запустить backend → проверить health → запустить сценарий
```

Семь читающих сценариев запускать на `full` — по 10 000 сущностей каждого основного типа; дамп восстанавливать перед каждым, поскольку подготовка сценария тоже создаёт данные.

```text
list-incidents
list-incident-history
search-aliens
get-incident
analytics-incidents
analytics-equipment
analytics-detentions
```

Остальные 33 сценария запускать на `clean` — без бизнес-сущностей, с пользователями и ролями; необходимые связанные данные сценарий создаёт сам.

```text
create-incident
update-incident
set-incident-threat-level
link-incident-alien
create-incident-comment
change-incident-status
create-incident-cleanup-report
change-incident-cleanup-status
create-alien
update-alien
start-incident-execution
complete-incident-execution
create-equipment
update-equipment
create-equipment-movement
update-equipment-movement
change-equipment-movement-status
create-detention-request
update-detention-request
change-detention-request-status
create-tender
update-tender
change-tender-status
create-tender-participant
update-tender-participant
select-tender-winner
receive-tender
issue-equipment
return-equipment
admit-detention
release-detention
assign-incident
attach-incident-file
```

Использовать одного виртуального пользователя и обычный HTTP; по текущим настройкам время — 61 секунда, прогрев — 10 циклов (для аналитики одна загрузка страницы), создание дополнительно ограничено 10 000 измеряемых циклов, а подготовка и прогрев исключены из замеров.

```text
backend: Java 17
JMeter: 5.6.3, Java 21
БД: PostgreSQL 15
```
