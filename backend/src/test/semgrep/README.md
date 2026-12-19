# Запуск Semgrep

Используйте Python 3.12+, JDK 17 и Allure CLI 2.46.2. Команды выполняйте из `backend`.

```bash
# Установка зависимостей
python3 -m venv target/semgrep-venv
source target/semgrep-venv/bin/activate
python -m pip install -r src/test/semgrep/requirements.txt
npm install --global allure-commandline@2.46.2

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
