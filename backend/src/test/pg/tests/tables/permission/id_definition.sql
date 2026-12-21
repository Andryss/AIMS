-- @name permission.id имеет свойства BIGSERIAL
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы permission
-- @feature Управление доступом
-- @object public.permission

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.serial_id_is('Генерация id и тип BIGSERIAL', 'permission');

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
