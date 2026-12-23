# Функциональное тестирование

Выполнять команды из `backend`. Нужны JDK 17, Allure CLI и
[общее окружение для тестов](../../../README.md#python-для-тестов-и-отчётов).

Запустить все функциональные тесты (профиль `functional-tests`) и сформировать Allure, PDF и покрытие JaCoCo.

```bash
source .venv/bin/activate
./src/test/functional/run.sh
```

Открыть отчёты.

```bash
open target/custom-tests/functional-test/report/index.html
open target/custom-tests/functional-test/report/summary.pdf
```
