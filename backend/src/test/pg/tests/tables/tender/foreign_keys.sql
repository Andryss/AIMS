-- @name tender имеет ожидаемые внешние ключи
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы tender
-- @feature Закупка оборудования
-- @object public.tender

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.foreign_keys_are(
    'Внешние ключи и правила удаления', 'tender',
    '[
        {"column": "incident_id", "target_table": "incident", "target_column": "id", "on_delete": "a", "column_count": 1},
        {"column": "equipment_movement_id", "target_table": "equipment_movement", "target_column": "id", "on_delete": "a", "column_count": 1},
        {"column": "created_by_user_id", "target_table": "app_user", "target_column": "id", "on_delete": "a", "column_count": 1}
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
