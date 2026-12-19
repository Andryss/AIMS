# Объемное тестирование

Выполнять команды из `backend`. Установить JMeter 5.6.3, Python 3.11+, Allure CLI и зависимости PDF.

```bash
jmeter --version
python3 --version
allure --version
python3 -m venv target/jmeter-venv
source target/jmeter-venv/bin/activate
python -m pip install -r src/test/scripts/summary/requirements.txt
```

Настроить отдельный стенд, учётную запись OPERATOR для сценариев и ADMIN для метрик, число партий и инцидентов в партии.

```bash
${EDITOR:-vi} src/test/volume/volume.properties
```

Настроить типы и шаги сценариев. Использовать изображения JPEG/PNG до 7 МБ из `fixtures`.

```bash
${EDITOR:-vi} src/test/volume/scenarios.json
```

Запустить тест и сформировать Allure и сводный PDF.

```bash
export AIMS_BASE_URL=http://test-host:8080
./src/test/volume/run.sh "$AIMS_BASE_URL"
```

Выполнить короткий прогон из двух партий по два инцидента с замером после каждой партии.

```bash
./src/test/volume/run.sh "$AIMS_BASE_URL" \
  -Jvolume.batch_size=2 -Jvolume.batches=2
```

Создать 500 инцидентов с замером после каждых пяти.

```bash
./src/test/volume/run.sh "$AIMS_BASE_URL" \
  -Jvolume.batch_size=5 -Jvolume.batches=100
```

Открыть сводный PDF и Allure последнего прогона.

```bash
open target/custom-tests/volume-test/report/summary.pdf
open target/custom-tests/volume-test/report/index.html
```

Пересобрать сводный PDF по сохранённым результатам.

```bash
python3 -B src/test/volume/generate_summary.py target/custom-tests/volume-test
```

Для выбранного прогона замените `target/custom-tests/volume-test` на `target/volume/<каталог-запуска>/allure-data`.

Повторно сформировать Allure и сводный PDF по JTL выбранного прогона.

```bash
results='target/volume/<каталог-запуска>'
python3 -B src/test/volume/report.py "$results"
open "$results/allure-report/index.html"
```

Открыть план в GUI. Основной поток находится в `Volume test`, вспомогательные модули — в `Library`.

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
