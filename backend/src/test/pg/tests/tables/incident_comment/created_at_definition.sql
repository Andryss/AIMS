-- @name incident_comment.created_at имеет ожидаемые свойства
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы incident_comment
-- @feature Управление инцидентами
-- @object public.incident_comment

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.column_is(
    'Тип, допустимость NULL и значение по умолчанию',
    'incident_comment',
    'created_at',
    'timestamp with time zone',
    false,
    'now()'
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
