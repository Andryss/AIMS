-- @name incident.attachment_file_ids имеет ожидаемые свойства
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы incident
-- @feature Управление инцидентами
-- @object public.incident

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.column_is(
    'Тип, допустимость NULL и значение по умолчанию',
    'incident',
    'attachment_file_ids',
    'jsonb',
    false,
    $value$'[]'::jsonb$value$
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
