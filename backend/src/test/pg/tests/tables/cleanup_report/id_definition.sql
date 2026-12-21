-- @name cleanup_report.id имеет свойства BIGSERIAL
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы cleanup_report
-- @feature Устранение последствий
-- @object public.cleanup_report

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.serial_id_is('Генерация id и тип BIGSERIAL', 'cleanup_report');

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
