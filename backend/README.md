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

JDK 17, Allure CLI 2 (`allure` в `PATH`). Для тестов БД — Docker Compose или Podman с Compose-провайдером.

Все команды выполняются из `backend`.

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

# Запуск через Maven
./mvnw -Pfunctional-tests test

# Запуск одного класса
./mvnw -Pfunctional-tests -Dtest=IncidentServiceImplTest test
```

## Тестирование бизнес-цикла

```bash
# Запуск всех E2E-тестов и формирование отчёта
./src/test/e2e/run.sh

# Запуск одного класса
./src/test/e2e/run.sh -Dtest=IncidentRegistrationE2ETest
./src/test/e2e/run.sh -Dtest=IncidentClassificationE2ETest

# Повторное формирование отчёта по последнему запуску
bash src/test/scripts/report.sh target/custom-tests/e2e-test

# Просмотр отчёта
allure open target/custom-tests/e2e-test/report
```

## Безопасность и права доступа

JDK 17 и Allure CLI 2.46.1 в `PATH`. Приложение и тестовая PostgreSQL запускаются автоматически;
отдельный стенд и браузер не требуются. Запросы выполняются настоящим `java.net.http.HttpClient`.

```bash
# Вся матрица доступа и Allure HTML, включая отчет при неуспешных проверках
./src/test/security/run.sh

# Только JUnit без построения HTML
./mvnw -Psecurity-tests test

# Повторная генерация и просмотр отчета
bash src/test/scripts/report.sh target/custom-tests/security-test
allure open target/custom-tests/security-test/report
```

Один параметризованный метод `SecurityAccessTest.endpointAccessMatchesRegistry` выполняет отдельную итерацию
полноты реестра и каждую пару «сценарий — роль». Реестр в `controller/security/SecurityAccessCases.cases()`
покрывает все REST-обработчики приложения из Spring MVC, включая отсутствующие в OpenAPI.
Технические обработчики Spring, actuator и статические ресурсы интерфейса в этот набор не входят.
Проверяется и фактический выбор обработчика: URL `/aliens/search` не может подменить сценарий `/aliens/{id}`.
Каждая HTTP-итерация получает чистую БД и временный каталог файлов. Параллельное выполнение отключено.

Чтобы добавить эндпоинт:

1. Запустите набор: проверка полноты укажет отсутствующую пару «HTTP-метод — шаблон пути».
2. Добавьте в `cases()` запись с методом, шаблоном пути, подготовкой корректного запроса и ожидаемыми кодами.
   Параметры пути, query и тело задаются в `PreparedRequest`; файл передается как multipart.
   Для API-ключа обязательны и `VALID_API_KEY`, и `INVALID_API_KEY`; их удаление тоже нарушает полноту.
3. Явно перечислите разрешенные и запрещенные роли, а также анонимный случай. Можно переиспользовать
   подходящую полную группу ожиданий. Ожидания не вычисляются из `@PreAuthorize` и `Role.getPermissions()`.
4. Для существующих ID и бизнес-состояний используйте `SecurityFixtures`. Не подменяйте положительный
   сценарий запросом несуществующего объекта. Для ограничений по владельцу или состоянию добавьте вариант
   той же операции с отдельным ID сценария. Для переходов статуса задавайте одинаковое действие для всех ролей;
   отдельно проверяйте назначенного/постороннего агента и отмену чужого объекта.
5. Для новой роли добавьте учетную запись в фикстуры и дополните все затронутые группы ожиданий.

При неполном реестре отчет содержит неуспешную карточку «Полнота реестра доступа», HTTP-матрица не запускается.
При полном — отдельные карточки всех сочетаний операции, сценария и способа аутентификации.
В шагах доступны подготовка, вход, фактические запрос и ответ, ожидаемый и полученный HTTP-код.
Ожидаемый `401`, `403` или `404` считается успешной проверкой при совпадении с реестром.
Пароли, JWT и API-ключи удаляются до записи вложений. Динамические порты и ID не меняют идентичность тестов.

Используются существующие `AllureTestDataWriter`, `AllureRunMetadataExtension`, `run-maven.sh` и `report.sh`.
Каталог `target/custom-tests/security-test` содержит `results`, HTML `report`, `history` и `logs`.
Для фикстур истории записываются реальные снимки существующим сервисом аудита.
CI перед HTTP-прогоном запускает также `SecurityRegistryTest` и `SecurityFixturesTest`.
История сохраняется между запусками раннера; `mvn clean` очищает `target` вместе с ней.
Surefire XML и логи остаются технической диагностикой. Несовпадение HTTP-кода и ошибка полноты реестра
делают прогон неуспешным; успешная генерация HTML не скрывает этот код завершения.

## Тесты БД

```bash
# Docker
./src/test/pg/run.sh

# Podman
CONTAINER_ENGINE=podman ./src/test/pg/run.sh

# Просмотр отчёта
allure open target/custom-tests/db-test/report
```

## Формирование и просмотр отчёта

```bash
# Формирование отчёта по последнему запуску
bash src/test/scripts/report.sh target/custom-tests/<TEST_DIR>

# Просмотр отчёта
allure open target/custom-tests/<TEST_DIR>/report
```
