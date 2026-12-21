-- @name monitoring_alert требует уникальности по external_event_id
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы monitoring_alert
-- @feature Мониторинг инцидентов
-- @object public.monitoring_alert

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.keys_are(
    'Ограничения уникальности', 'monitoring_alert', 'UNIQUE',
    '[{"columns": ["external_event_id"]}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
