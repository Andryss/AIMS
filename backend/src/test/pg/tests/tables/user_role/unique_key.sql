-- @name user_role не содержит табличных ограничений UNIQUE
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы user_role
-- @feature Управление доступом
-- @object public.user_role

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.keys_are(
    'Ограничения уникальности', 'user_role', 'UNIQUE',
    '[]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
