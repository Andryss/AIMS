# Объемное тестирование

Выполнять команды из `backend`. Установить JMeter 5.6.3, Python 3.11+ и Allure CLI; проверить доступность команд.

```bash
jmeter --version
python3 --version
allure --version
```

Настроить отдельный стенд, учётную запись OPERATOR для сценариев и ADMIN для метрик, число партий и инцидентов в партии.

```bash
${EDITOR:-vi} src/test/volume/volume.properties
```

Настроить типы и шаги сценариев. Использовать изображения JPEG/PNG до 7 МБ из `fixtures`.

```bash
${EDITOR:-vi} src/test/volume/scenarios.json
```

Запустить тест и сформировать Allure.

```bash
export AIMS_BASE_URL=http://test-host:8080
./src/test/volume/run.sh "$AIMS_BASE_URL"
```

Выполнить короткий прогон: две партии по два инцидента, замер после каждой партии.

```bash
./src/test/volume/run.sh "$AIMS_BASE_URL" \
  -Jvolume.batch_size=2 -Jvolume.batches=2
```

Создать 500 инцидентов с замером после каждых пяти.

```bash
./src/test/volume/run.sh "$AIMS_BASE_URL" \
  -Jvolume.batch_size=5 -Jvolume.batches=100
```

Открыть Allure последнего прогона.

```bash
open target/custom-tests/volume-test/report/index.html
```

Повторно сформировать Allure по JTL выбранного прогона.

```bash
results='target/volume/<каталог-запуска>'
python3 -B src/test/volume/report.py "$results"
open "$results/allure-report/index.html"
```

Открыть план в GUI: основной поток находится в `Volume test`, вспомогательные модули — в `Library`.

```bash
(
  cd src/test/volume
  jmeter -t volume.jmx -q volume.properties "-Jvolume.base_url=$AIMS_BASE_URL"
)
```

Сформировать и открыть общий Allure всех видов тестирования.

```bash
bash src/test/scripts/report-all.sh
open target/custom-tests/all-tests/report/index.html
```
