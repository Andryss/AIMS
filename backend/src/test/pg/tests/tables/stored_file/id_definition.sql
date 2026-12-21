-- @name stored_file.id имеет свойства BIGSERIAL
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы stored_file
-- @feature Работа с файлами
-- @object public.stored_file

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.serial_id_is(
    'Тип, обязательность, генерация и привязка последовательности соответствуют ожиданию',
    'stored_file'
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
