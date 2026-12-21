-- @name permission.id является первичным ключом
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы permission
-- @feature Управление доступом
-- @object public.permission

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.keys_are(
    'Первичный ключ', 'permission', 'PRIMARY KEY',
    '[{"columns": ["id"]}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
