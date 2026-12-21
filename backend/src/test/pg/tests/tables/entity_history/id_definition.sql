-- @name entity_history.id имеет свойства BIGSERIAL
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы entity_history
-- @feature История изменений
-- @object public.entity_history

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.serial_id_is('Генерация id и тип BIGSERIAL', 'entity_history');

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
