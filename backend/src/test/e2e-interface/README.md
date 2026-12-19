# Тестирование интерфейса

Профиль `e2e-interface` запускает два независимых Selenium-сценария в Chrome, Firefox и Edge.
Каждый сценарий выполняется в трёх headless-браузерах: всего шесть проверок.
Один класс с суффиксом `E2EInterfaceTest` отвечает за одно требование.

| Требование | Класс | Проверка |
| --- | --- | --- |
| SRS 3.2.2 | `IncidentFormE2EInterfaceTest` | Отметки обязательности и инструкции загрузки до отправки формы |
| SRS 3.3.2 | `IncidentServerErrorE2EInterfaceTest` | Ошибка загрузки карточки и восстановление |

## Окружение

Нужны JDK 17, Node.js/npm и Allure CLI 2.46.2, как в существующем E2E-наборе.
Selenium Manager устанавливает Chrome, Firefox и Edge зафиксированных в `pom.xml` версий.
Selenium использует отдельную браузерную сессию для каждого сценария.
Профиль собирает frontend и запускает Spring Boot с тестовым PostgreSQL; отдельный сервер приложения не нужен.
Сетевая блокировка применяется через WebDriver BiDi к точному URL одной карточки и очищается в `finally`.
Как и в бизнес-сценариях, браузеры задаются через `@MethodSource("browsers")` и записываются в Allure.

## Запуск из backend

```bash
# Подготовка окружения для PDF (Python 3.10+)
python3 -m venv target/summary-venv
source target/summary-venv/bin/activate
python -m pip install -r src/test/scripts/summary/requirements.txt

# Весь интерфейсный набор и отчёты Allure и PDF
./src/test/e2e-interface/run.sh

# Один класс
./src/test/e2e-interface/run.sh -Dtest=IncidentFormE2EInterfaceTest
./src/test/e2e-interface/run.sh -Dtest=IncidentServerErrorE2EInterfaceTest

# Обратный порядок классов
./src/test/e2e-interface/run.sh -Dsurefire.runOrder=reversealphabetical

# Только Maven без генерации отчётов
./mvnw -Pe2e-interface test

# Повторная генерация и просмотр HTML
bash src/test/scripts/report.sh target/custom-tests/e2e-interface-test
allure open target/custom-tests/e2e-interface-test/report

# Повторная генерация PDF из сохранённого Allure без запуска тестов
python3 -B src/test/e2e-interface/generate_summary.py target/custom-tests/e2e-interface-test
```

Каждый новый прогон заменяет предыдущие результаты своего набора и сохраняет его историю.
Запускайте Maven-профили последовательно в одном checkout: они используют общую папку `target/test-classes`.

## Отчёт и изоляция

Отчёт «Тестирование интерфейса AIMS» хранится в `target/custom-tests/e2e-interface-test/report/index.html`.
В том же каталоге набора находятся `results`, `logs/surefire`, `history` и журналы оболочки.
В Allure записываются SRS ID, действия, скриншоты контрольных состояний, ожидаемые и фактические значения.

UI-классы имеют тег `e2e-interface` и наследуемый тег `e2e`.
Обычный Maven-прогон исключает оба тега; профиль бизнес-цикла `e2e` исключает `e2e-interface`.
Фильтрация тегами действует и с `-Dtest`, поэтому выбор класса из другого набора не обходит изоляцию.
Пустой выбор тестов считается ошибкой.

Бизнес-цикл продолжает использовать `target/custom-tests/e2e-test` и собственную историю.
Workflow `e2e-interface-test.yml` выполняет UI-набор отдельно и публикует Allure и PDF в одном артефакте.
