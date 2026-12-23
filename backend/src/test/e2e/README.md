# Тестирование бизнес-цикла

Выполняйте команды из `backend`. Нужны JDK 17, Node.js/npm, Allure CLI 2.46.2 и
[общее Python-окружение для тестов и отчётов](../../../README.md#python-для-тестов-и-отчётов).
Приложение и временный PostgreSQL запускаются автоматически.

Запустить весь набор бизнес-сценариев в Chrome, Firefox и Edge и сформировать Allure и сводный PDF.

```bash
source .venv/bin/activate
./src/test/e2e/run.sh
```

Запускайте Maven-профили последовательно в одном checkout.
Новый прогон заменяет предыдущие результаты бизнес-цикла.

Повторно сформировать Allure и сводный PDF по сохранённым результатам без запуска тестов.

```bash
bash src/test/scripts/report.sh target/custom-tests/e2e-test
python3 -B src/test/e2e/generate_summary.py target/custom-tests/e2e-test
```

Открыть Allure.

```bash
allure open target/custom-tests/e2e-test/report
```

Сводный PDF: `target/custom-tests/e2e-test/report/summary.pdf`. Откройте его в PDF-просмотрщике.
