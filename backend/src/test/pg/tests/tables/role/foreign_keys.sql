-- @name role не содержит внешних ключей
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы role
-- @feature Управление доступом
-- @object public.role

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.foreign_keys_are(
    'Внешние ключи и правила удаления', 'role',
    '[]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
