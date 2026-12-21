-- @name permission требует уникальности по code
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы permission
-- @feature Управление доступом
-- @object public.permission

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.keys_are(
    'Ограничения уникальности', 'permission', 'UNIQUE',
    '[{"columns": ["code"]}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
