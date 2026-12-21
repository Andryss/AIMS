-- @name detention_request содержит ожидаемый набор колонок
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы detention_request
-- @feature Задержание
-- @object public.detention_request

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.table_columns_are(
    'Состав и порядок колонок', 'detention_request',
    ARRAY[
        'id', 'incident_id', 'subject_name', 'subject_description', 'alien_id',
        'duration_days', 'status', 'created_by_user_id', 'reviewed_by_user_id',
        'created_at', 'updated_at', 'admitted_at', 'released_at'
    ]
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
