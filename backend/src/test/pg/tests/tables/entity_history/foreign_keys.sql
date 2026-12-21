-- @name entity_history имеет ожидаемые внешние ключи
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы entity_history
-- @feature История изменений
-- @object public.entity_history

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.foreign_keys_are(
    'Внешние ключи и правила удаления', 'entity_history',
    '[
        {"column": "changed_by_user_id", "target_table": "app_user", "target_column": "id", "on_delete": "a", "column_count": 1}
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
