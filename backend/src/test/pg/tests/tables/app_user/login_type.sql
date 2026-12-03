-- @name app_user.login имеет тип text
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы app_user
-- @feature Управление пользователями
-- @object public.app_user.login

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.column_type_is(
    'Тип login соответствует ожиданию',
    'app_user',
    'login',
    'text'
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
