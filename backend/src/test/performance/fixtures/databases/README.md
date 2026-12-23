# Тестовый стенд и дампы БД

Из `backend` собрать приложение с JDK 17.

```bash
./mvnw package -DskipTests
```

Поднять отдельный PostgreSQL на порту 5433 с БД `aims` и пользователем `postgres` / `postgres`;
для Docker заменить `podman` на `docker`.

```bash
container=(podman)
"${container[@]}" run -d --name aims-performance-report-db \
  -e POSTGRES_DB=aims -e POSTGRES_USER=postgres -e POSTGRES_PASSWORD=postgres \
  -p 127.0.0.1:5433:5432 -v aims-performance-report-data:/var/lib/postgresql/data \
  --cpus=2 --memory=3g postgres:15-alpine
"${container[@]}" exec aims-performance-report-db pg_isready -h 127.0.0.1 -U postgres -d aims
```

Выбрать дамп: `clean` — только пользователи и роли, `small` — по 100 бизнес-сущностей,
`full` — по 10 000 каждого основного типа.

```bash
dump=src/test/performance/fixtures/databases/full.dump
```

Перед каждым сценарием остановить backend (Ctrl+C), заново выбрать нужный дамп
и заменить им содержимое отдельной тестовой БД.

```bash
"${container[@]}" exec aims-performance-report-db dropdb -U postgres --if-exists --force aims
"${container[@]}" exec aims-performance-report-db createdb -U postgres aims
"${container[@]}" exec -i aims-performance-report-db pg_restore -U postgres -d aims --exit-on-error < "$dump"
"${container[@]}" exec aims-performance-report-db vacuumdb -U postgres --analyze-only -d aims
```

Запустить backend на порту 18080 с отдельной БД и отключённым демозаполнением.

```bash
java -jar target/backend-*.jar \
  --aims.demo-data.enabled=false \
  --server.port=18080 \
  --spring.datasource.url=jdbc:postgresql://127.0.0.1:5433/aims \
  --spring.datasource.username=postgres --spring.datasource.password=postgres
```

В другом терминале проверить готовность API и перейти к [запуску сценариев](../../README.md).

```bash
export AIMS_BASE_URL=http://127.0.0.1:18080
curl --fail --retry 30 --retry-connrefused --retry-delay 1 "$AIMS_BASE_URL/actuator/health"
```
