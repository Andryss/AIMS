-- @name monitoring_alert содержит ожидаемый набор колонок
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы monitoring_alert
-- @feature Мониторинг инцидентов
-- @object public.monitoring_alert

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.table_columns_are(
    'Состав и порядок колонок', 'monitoring_alert',
    ARRAY[
        'id', 'external_event_id', 'source_system', 'status', 'event_type', 'location',
        'detected_at', 'description', 'media_urls', 'raw_payload', 'incident_id',
        'received_at', 'created_at'
    ]
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
