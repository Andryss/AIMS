-- @name role_permission содержит ожидаемый набор колонок
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы role_permission
-- @feature Управление доступом
-- @object public.role_permission

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.table_columns_are(
    'Состав и порядок колонок', 'role_permission',
    ARRAY[
        'role_id', 'permission_id'
    ]
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
