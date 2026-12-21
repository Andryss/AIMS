-- @name alien.created_at имеет ожидаемые свойства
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
    'created_at',
    'timestamp without time zone',
    false,
    'now()'
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
