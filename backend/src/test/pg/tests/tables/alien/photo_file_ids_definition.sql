-- @name alien.photo_file_ids имеет ожидаемые свойства
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы alien
-- @feature База знаний об инопланетянах
-- @object public.alien

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.column_is(
    'Тип, допустимость NULL и значение по умолчанию',
    'alien',
    'photo_file_ids',
    'jsonb',
    false,
    $value$'[]'::jsonb$value$
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
