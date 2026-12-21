-- @name tender.updated_at имеет ожидаемые свойства
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы tender
-- @feature Закупка оборудования
-- @object public.tender

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.column_is(
    'Тип, допустимость NULL и значение по умолчанию',
    'tender',
    'updated_at',
    'timestamp with time zone',
    false,
    'now()'
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
