# Объемное тестирование

Выполнять команды из `backend` для работающего [тестового стенда](../stand/README.md) с
[общим окружением для тестов](../../../README.md#python-для-тестов-и-отчётов).
Нужны JMeter 5.6.3 и Allure CLI в `PATH`; `run.sh` использует `.venv` автоматически.

Указать адрес стенда и учётные данные.

```bash
${EDITOR:-vi} src/test/volume/volume.properties
export AIMS_BASE_URL=http://127.0.0.1:18080
```

Создать 1000 инцидентов с замером после каждых пяти. Allure и PDF формируются автоматически.

```bash
./src/test/volume/run.sh "$AIMS_BASE_URL" \
  -Jvolume.batch_size=5 -Jvolume.batches=200
```

Для короткой проверки создать четыре инцидента.

```bash
./src/test/volume/run.sh "$AIMS_BASE_URL" \
  -Jvolume.batch_size=2 -Jvolume.batches=2
```

Сохранить каталог из строки `Results:`. При необходимости пересобрать Allure и PDF без повторного запуска теста.

```bash
results='target/volume/<каталог-запуска>'
./src/test/volume/run.sh report "$results"
```

Открыть последние отчёты.

```bash
open target/custom-tests/volume-test/report/index.html
open target/custom-tests/volume-test/report/summary.pdf
```

Сохранить готовые отчёты в `docs`.

```bash
mkdir -p ../docs/test-reports/volume-test
cp target/custom-tests/volume-test/report/{index.html,summary.pdf} ../docs/test-reports/volume-test/
```
