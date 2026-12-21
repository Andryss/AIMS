-- @name role_permission имеет ожидаемые внешние ключи
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы role_permission
-- @feature Управление доступом
-- @object public.role_permission

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.foreign_keys_are(
    'Внешние ключи и правила удаления', 'role_permission',
    '[
        {"column": "role_id", "target_table": "role", "target_column": "id", "on_delete": "c", "column_count": 1},
        {"column": "permission_id", "target_table": "permission", "target_column": "id", "on_delete": "c", "column_count": 1}
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
