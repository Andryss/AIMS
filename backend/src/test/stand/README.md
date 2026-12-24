# Запуск локального тестового стенда

На работающем стенде можно [загрузить каталог видов с фотографиями](aliens/README.md).
Он сохраняет текущие данные и не требует восстановления БД.

Стенд состоит из backend на `http://127.0.0.1:18080` и отдельной БД PostgreSQL 15.
Понадобятся JDK 17, Podman или Docker и curl.
Выполнять команды из каталога `backend` в одном терминале до шага проверки API.

## 1. Собрать приложение

```bash
./mvnw package -DskipTests
```

## 2. Запустить PostgreSQL

Для Docker указать `container=docker`. Если порт 5433 занят, задать свободный порт в `db_port`.
Создать контейнер один раз.

```bash
container=podman
db_port=5433
"$container" run -d --name aims-test-db \
  -e POSTGRES_DB=aims -e POSTGRES_USER=postgres -e POSTGRES_PASSWORD=postgres \
  -p "127.0.0.1:${db_port}:5432" -v aims-test-data:/var/lib/postgresql/data \
  postgres:15-alpine
```

Дождаться ответа `accepting connections`. Если БД ещё запускается, повторить проверку.

```bash
"$container" exec aims-test-db pg_isready -h 127.0.0.1 -U postgres -d aims
```

## 3. Загрузить тестовые данные

Выбрать один из дампов в `src/test/stand`.

| Дамп | Содержимое |
| --- | --- |
| `clean.dump` | Только пользователи и роли |
| `small.dump` | По 100 сущностей каждого основного типа |
| `full.dump` | По 10 000 сущностей каждого основного типа |

**Восстановление удаляет текущие данные БД `aims` в контейнере `aims-test-db`.**
Если backend уже запущен, сначала остановить его сочетанием Ctrl+C.

```bash
dump=src/test/stand/small.dump
"$container" exec aims-test-db dropdb -U postgres --if-exists --force aims
"$container" exec aims-test-db createdb -U postgres aims
"$container" exec -i aims-test-db pg_restore -U postgres -d aims --exit-on-error < "$dump"
"$container" exec aims-test-db vacuumdb -U postgres --analyze-only -d aims
```

## 4. Запустить backend

Отключить демозаполнение, чтобы сохранить набор данных из дампа.

```bash
java -jar target/backend-*.jar \
  --aims.demo-data.enabled=false \
  --server.port=18080 \
  --spring.datasource.url="jdbc:postgresql://127.0.0.1:$db_port/aims" \
  --spring.datasource.username=postgres --spring.datasource.password=postgres
```

## 5. Проверить готовность стенда

В другом терминале задать адрес стенда и проверить, что API возвращает статус `UP`.

```bash
export AIMS_BASE_URL=http://127.0.0.1:18080
curl --fail --retry 30 --retry-connrefused --retry-delay 1 "$AIMS_BASE_URL/actuator/health"
```

## Остановка и повторный запуск

Остановить backend сочетанием Ctrl+C, затем остановить БД в том же терминале.

```bash
"$container" stop aims-test-db
```

Для повторного запуска с сохранёнными данными задать прежние значения `container` и `db_port`,
запустить контейнер и дождаться готовности БД, как в шаге 2.

```bash
"$container" start aims-test-db
```

Чтобы заменить данные, повторить шаг 3. Затем запустить backend и проверить API по шагам 4 и 5.
