# Тестирование интерфейса

Выполняйте команды из `backend` с [общим окружением для тестов](../../../README.md#python-для-тестов-и-отчётов).
Дополнительно нужен Node.js/npm. Отдельный сервер приложения не требуется.

Запустить UI-тесты в Chrome, Firefox и Edge и сформировать Allure и сводный PDF.

```bash
./src/test/e2e-interface/run.sh
```

Запустить один класс.

```bash
./src/test/e2e-interface/run.sh -Dtest=IncidentFieldErrorsE2EInterfaceTest
```

Указать фактическую версию локального Edge, если она отличается от версии в `pom.xml`.

```bash
./src/test/e2e-interface/run.sh "-De2e.edge.version=<установленная-версия>"
```

Запустить через Maven без формирования отчётов.

```bash
./mvnw -Pe2e-interface test
```

Запускайте Maven-профили последовательно в одном checkout.
Новый прогон заменяет предыдущие результаты UI-набора.

Открыть сводный PDF и Allure последнего прогона.

```bash
open target/custom-tests/e2e-interface-test/report/summary.pdf
allure open target/custom-tests/e2e-interface-test/report
```

Повторно сформировать Allure по сохранённым результатам.

```bash
bash src/test/scripts/report.sh target/custom-tests/e2e-interface-test
```

Пересобрать сводный PDF из сохранённого Allure без запуска тестов.

```bash
python3 -B src/test/e2e-interface/generate_summary.py target/custom-tests/e2e-interface-test
```
