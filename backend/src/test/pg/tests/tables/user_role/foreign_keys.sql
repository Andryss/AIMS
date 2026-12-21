-- @name user_role имеет ожидаемые внешние ключи
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы user_role
-- @feature Управление доступом
-- @object public.user_role

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.foreign_keys_are(
    'Внешние ключи и правила удаления', 'user_role',
    '[
        {"column": "user_id", "target_table": "app_user", "target_column": "id", "on_delete": "c", "column_count": 1},
        {"column": "role_id", "target_table": "role", "target_column": "id", "on_delete": "c", "column_count": 1}
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
