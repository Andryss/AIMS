-- @name app_user содержит ожидаемый набор колонок
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы app_user
-- @feature Управление пользователями
-- @object public.app_user

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.table_columns_are(
    'Состав и порядок колонок соответствует ожиданию',
    'app_user',
    ARRAY['id', 'login', 'password_hash']
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
