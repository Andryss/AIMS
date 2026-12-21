-- @name tender содержит ожидаемый набор колонок
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы tender
-- @feature Закупка оборудования
-- @object public.tender

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.table_columns_are(
    'Состав и порядок колонок', 'tender',
    ARRAY[
        'id', 'equipment_type', 'quantity', 'conditions', 'incident_id',
        'equipment_movement_id', 'status', 'created_by_user_id', 'created_at', 'updated_at',
        'completed_at'
    ]
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
