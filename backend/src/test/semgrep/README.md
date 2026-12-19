# Запуск Semgrep

Выполняйте команды из `backend` с [общим окружением для тестов](../../../README.md#python-для-тестов-и-отчётов).

```bash
# Запуск проверок и формирование Allure и PDF
./src/test/semgrep/run.sh

# Просмотр отчётов
open target/custom-tests/semgrep-test/report/summary.pdf
allure open target/custom-tests/semgrep-test/report

# Повторное формирование Allure-отчёта по последнему запуску
bash src/test/scripts/report.sh target/custom-tests/semgrep-test

# Пересборка PDF из сохранённого Allure
python3 -B src/test/semgrep/generate_summary.py target/custom-tests/semgrep-test

# Просмотр JSON/SARIF и списка выполненных правил
ls target/custom-tests/semgrep-test/artifacts
```
