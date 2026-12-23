# Тестирование базы данных

Выполнять команды из `backend`. Нужен запущенный Docker или Podman с Compose.
Скрипт создаёт временную БД PostgreSQL, применяет миграции Liquibase,
запускает все SQL-сценарии pgTAP и формирует Allure и PDF. Запускать приложение не требуется.

Запустить все тесты через Docker.

```bash
./src/test/pg/run.sh
```

Или через Podman.

```bash
CONTAINER_ENGINE=podman ./src/test/pg/run.sh
```

Открыть отчёты на macOS.

```bash
open target/custom-tests/db-test/report/index.html
open target/custom-tests/db-test/report/summary.pdf
```

Сохранить отчёты в `docs`.

```bash
mkdir -p ../docs/test-reports/db-test
cp target/custom-tests/db-test/report/{index.html,summary.pdf} ../docs/test-reports/db-test/
```
