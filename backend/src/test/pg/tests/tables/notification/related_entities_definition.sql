-- @name notification.related_entities имеет ожидаемые свойства
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы notification
-- @feature Уведомления
-- @object public.notification

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.column_is(
    'Тип, допустимость NULL и значение по умолчанию',
    'notification',
    'related_entities',
    'jsonb',
    false,
    $value$'[]'::jsonb$value$
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
