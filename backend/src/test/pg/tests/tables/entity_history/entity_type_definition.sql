-- @name entity_history.entity_type имеет ожидаемые свойства
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы entity_history
-- @feature История изменений
-- @object public.entity_history

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.column_is(
    'Тип, допустимость NULL и значение по умолчанию',
    'entity_history',
    'entity_type',
    'text',
    false,
    NULL
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
