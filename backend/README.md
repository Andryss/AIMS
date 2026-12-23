# AIMS Backend

## Сборка и запуск

### 1. Собрать приложение

```sh
cd frontend
npm ci
npm run build:backend
cd ../backend
./mvnw clean package -DskipTests
cd ..
```

### 2. Перенести исполняемый файл

```sh
export AIMS_SSH_USER=YOUR_SSH_USER
export AIMS_HOST=TARGET_HOST
export AIMS_SSH_PORT=22
export AIMS_PORT=18080

ssh -p "$AIMS_SSH_PORT" "$AIMS_SSH_USER@$AIMS_HOST" 'mkdir -p "$HOME/aims"'
scp -P "$AIMS_SSH_PORT" backend/target/backend-*.jar \
  "$AIMS_SSH_USER@$AIMS_HOST:aims/aims.jar"
```

### 3. Заполнить переменные окруженя

До первого развёртывания заполнить файл с переменными окружения:

```sh
cd "$HOME/aims"
cp .env.example .env
chmod 600 .env
vi .env
```

### 4. Создать скрипт запуска

На сервере создать `run.sh` со следующим содержимым:

```sh
#!/bin/sh
set -eu
cd "$(dirname "$0")"
set -a
. ./.env
set +a
exec "${JAVA_HOME:+$JAVA_HOME/bin/}java" -jar "${AIMS_JAR:-./aims.jar}" "$@"
```

Затем запустить его:

```sh
cd "$HOME/aims"
chmod u+x run.sh
./run.sh
```

### 5. Пробросить порт и проверить запуск

```sh
ssh -N -p "$AIMS_SSH_PORT" \
  -L "127.0.0.1:$AIMS_PORT:127.0.0.1:$AIMS_PORT" "$AIMS_SSH_USER@$AIMS_HOST"
```

## Локальная разработка и тестирование

Нужны JDK 17 и Allure CLI 2.46.2 (`allure` в `PATH`). Установить Allure можно через
`npm install --global allure-commandline@2.46.2`.
Для тестов БД нужен Docker Compose или Podman с Compose-провайдером.

Все команды выполняются из `backend`.

### Тестовый стенд

[Запуск backend и PostgreSQL, загрузка тестовых данных и проверка API](src/test/stand/README.md).

### Python для тестов и отчётов

```bash
python3 -m venv .venv
source .venv/bin/activate
python3 -m pip install -r src/test/requirements.txt
python3 -m playwright install chromium --only-shell
```

В новом терминале достаточно выполнить `source .venv/bin/activate`.
Для PDF нужен Arial, Liberation Sans или DejaVu Sans. Chromium используется для графиков JMeter.

## Запуск приложения

```bash
./mvnw spring-boot:run
```

## Сборка и полный набор тестов

```bash
./mvnw verify
```

## API, обработчики очереди и классификация

```bash
./mvnw -Pbackend-tests clean verify
```

## Функциональные тесты

```bash
# Запуск и формирование отчета
./src/test/functional/run.sh

# Пересборка PDF из сохранённых Allure и JaCoCo
python3 -B src/test/functional/generate_summary.py target/custom-tests/functional-test

# Запуск через Maven
./mvnw -Pfunctional-tests test

# Запуск одного класса
./mvnw -Pfunctional-tests -Dtest=IncidentServiceImplTest test
```

## Тестирование бизнес-цикла

```bash
# Запуск всех E2E-тестов и формирование Allure и PDF
./src/test/e2e/run.sh

# Запуск одного класса
./src/test/e2e/run.sh -Dtest=IncidentRegistrationE2ETest
./src/test/e2e/run.sh -Dtest=IncidentClassificationE2ETest

# Повторное формирование Allure из результатов последнего запуска
bash src/test/scripts/report.sh target/custom-tests/e2e-test

# Пересборка report/summary.pdf из сохранённого Allure
python3 -B src/test/e2e/generate_summary.py target/custom-tests/e2e-test

# Просмотр отчёта
allure open target/custom-tests/e2e-test/report
```

## Интерфейсные E2E-тесты

[Инструкция запуска и отчёты Allure и PDF](src/test/e2e-interface/README.md).
Каждое требование проверяется отдельным классом с суффиксом `E2EInterfaceTest`.
Профиль `e2e-interface` выполняет эти проверки в Chrome, Firefox и Edge отдельно от бизнес-цикла.

```bash
# Запуск UI-сценариев и формирование Allure и PDF
./src/test/e2e-interface/run.sh

# Только одно требование
./src/test/e2e-interface/run.sh -Dtest=IncidentFormE2EInterfaceTest

# Maven без генерации отчётов
./mvnw -Pe2e-interface test

# Пересборка report/summary.pdf из сохранённого Allure
python3 -B src/test/e2e-interface/generate_summary.py target/custom-tests/e2e-interface-test

# Просмотр отчёта
allure open target/custom-tests/e2e-interface-test/report
```

## Тестирование безопасности (доступ к API)

```bash
# Запуск тестов и формирование Allure и PDF
./src/test/security/run.sh

# Maven без генерации отчётов
./mvnw -Psecurity-tests test

# Пересборка Allure по последнему запуску
bash src/test/scripts/report.sh target/custom-tests/security-test

# Пересборка PDF из сохранённого Allure
python3 -B src/test/security/generate_summary.py target/custom-tests/security-test

# Просмотр отчётов
open target/custom-tests/security-test/report/summary.pdf
allure open target/custom-tests/security-test/report
```

## Тестирование производительности

[Запуск JMeter, сводный PDF и отчёты по операциям](src/test/performance/README.md).

## Нагрузочное тестирование

[Сценарии JMeter, настройки нагрузки и сводный PDF по ролям](src/test/load/README.md).

## Стрессовое тестирование

[Рост нагрузки до первой ошибки и сводный PDF по результатам JMeter и Allure](src/test/stress/README.md).

## Объемное тестирование

[Накопление инцидентов, рост БД и файлов, сводный PDF о расходе места](src/test/volume/README.md).

## Тестирование безопасности (статический анализ)

[Запуск Semgrep и формирование отчётов Allure и PDF](src/test/semgrep/README.md).

## Тесты БД

[Запуск всех тестов pgTAP через Docker или Podman и сохранение отчётов Allure и PDF](src/test/pg/README.md).

## Формирование и просмотр отчёта

```bash
# Формирование отчёта по последнему запуску
bash src/test/scripts/report.sh target/custom-tests/<TEST_DIR>

# Просмотр отчёта
allure open target/custom-tests/<TEST_DIR>/report

# Сборка общего Allure и объединение готовых report/summary.pdf в порядке тест-плана
bash src/test/scripts/report-all.sh

# Просмотр общих отчётов
open target/custom-tests/all-tests/report/summary.pdf
open target/custom-tests/all-tests/report/index.html
```
