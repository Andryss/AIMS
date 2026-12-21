-- @name cleanup_report содержит ожидаемый набор колонок
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы cleanup_report
-- @feature Устранение последствий
-- @object public.cleanup_report

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.table_columns_are(
    'Состав и порядок колонок', 'cleanup_report',
    ARRAY[
        'id', 'incident_id', 'description', 'attachment_file_ids', 'created_by_user_id',
        'created_at'
    ]
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
