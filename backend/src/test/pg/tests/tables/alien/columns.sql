-- @name alien содержит ожидаемый набор колонок
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы alien
-- @feature База знаний об инопланетянах
-- @object public.alien

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.table_columns_are(
    'Состав и порядок колонок', 'alien',
    ARRAY[
        'id', 'name', 'description', 'threat_level', 'classification_key', 'photo_file_ids',
        'created_at'
    ]
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
