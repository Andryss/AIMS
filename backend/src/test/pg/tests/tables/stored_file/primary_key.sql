-- @name Первичный ключ stored_file состоит из id
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы stored_file
-- @feature Работа с файлами
-- @object public.stored_file

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.keys_are(
    'Первичный ключ состоит из id',
    'stored_file',
    'PRIMARY KEY',
    '[
        {
            "columns": [
                "id"
            ]
        }
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
