-- @name incident содержит ожидаемый набор колонок
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы incident
-- @feature Управление инцидентами
-- @object public.incident

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.table_columns_are(
    'Состав и порядок колонок', 'incident',
    ARRAY[
        'id', 'status', 'event_type', 'location', 'detected_at', 'description',
        'victim_count', 'threat_level', 'attachment_file_ids', 'created_by_user_id',
        'responsible_user_id', 'executor_user_ids', 'created_at', 'updated_at', 'alien_id',
        'cleanup_status', 'cleanup_report_id', 'monitoring_alert_id'
    ]
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
