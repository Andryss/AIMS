-- @name tender_participant содержит ожидаемый набор колонок
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы tender_participant
-- @feature Закупка оборудования
-- @object public.tender_participant

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.table_columns_are(
    'Состав и порядок колонок', 'tender_participant',
    ARRAY[
        'id', 'tender_id', 'name', 'proposal', 'status', 'created_by_user_id', 'created_at',
        'updated_at'
    ]
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
