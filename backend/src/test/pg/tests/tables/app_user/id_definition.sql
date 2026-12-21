-- @name app_user.id имеет свойства BIGSERIAL
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы app_user
-- @feature Управление пользователями
-- @object public.app_user

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.serial_id_is(
    'Тип, обязательность, генерация и привязка последовательности соответствуют ожиданию',
    'app_user'
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
