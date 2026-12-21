-- @name tender_participant имеет ожидаемые внешние ключи
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы tender_participant
-- @feature Закупка оборудования
-- @object public.tender_participant

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.foreign_keys_are(
    'Внешние ключи и правила удаления', 'tender_participant',
    '[
        {"column": "tender_id", "target_table": "tender", "target_column": "id", "on_delete": "a", "column_count": 1},
        {"column": "created_by_user_id", "target_table": "app_user", "target_column": "id", "on_delete": "a", "column_count": 1}
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
