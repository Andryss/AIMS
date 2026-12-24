# Тестирование безопасности (доступ к API)

Выполняйте команды из `backend`. Нужны JDK 17, Allure CLI и
[общее Python-окружение для тестов и отчётов](../../../README.md#python-для-тестов-и-отчётов).
Приложение и временный PostgreSQL запускаются автоматически.

Запустить тесты по настоящему HTTP и сформировать Allure и сводный PDF.

```bash
source .venv/bin/activate
./src/test/security/run.sh
```

Запустить только тесты через Maven, без формирования отчётов.

```bash
./mvnw -Psecurity-tests test
```

Повторно сформировать Allure и PDF по сохранённым результатам без запуска тестов.

```bash
bash src/test/scripts/report.sh target/custom-tests/security-test
python3 -B src/test/security/generate_summary.py target/custom-tests/security-test
```

Открыть отчёты последнего прогона.

```bash
allure open target/custom-tests/security-test/report
open target/custom-tests/security-test/report/summary.pdf
```
