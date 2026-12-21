-- @name Первичный ключ role_permission состоит из role_id, permission_id
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы role_permission
-- @feature Управление доступом
-- @object public.role_permission

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.keys_are(
    'Первичный ключ', 'role_permission', 'PRIMARY KEY',
    '[{"columns": ["role_id", "permission_id"]}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
