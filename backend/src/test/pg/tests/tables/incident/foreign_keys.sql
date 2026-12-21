-- @name incident имеет ожидаемые внешние ключи
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы incident
-- @feature Управление инцидентами
-- @object public.incident

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.foreign_keys_are(
    'Внешние ключи и правила удаления', 'incident',
    '[
        {"column": "created_by_user_id", "target_table": "app_user", "target_column": "id", "on_delete": "a", "column_count": 1},
        {"column": "responsible_user_id", "target_table": "app_user", "target_column": "id", "on_delete": "a", "column_count": 1},
        {"column": "alien_id", "target_table": "alien", "target_column": "id", "on_delete": "a", "column_count": 1},
        {"column": "cleanup_report_id", "target_table": "cleanup_report", "target_column": "id", "on_delete": "a", "column_count": 1},
        {"column": "monitoring_alert_id", "target_table": "monitoring_alert", "target_column": "id", "on_delete": "a", "column_count": 1}
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
