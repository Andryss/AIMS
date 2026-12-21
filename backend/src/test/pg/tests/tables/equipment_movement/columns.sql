-- @name equipment_movement содержит ожидаемый набор колонок
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_movement
-- @feature Учёт оборудования
-- @object public.equipment_movement

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.table_columns_are(
    'Состав и порядок колонок', 'equipment_movement',
    ARRAY[
        'id', 'operation', 'status', 'incident_id', 'equipment_type', 'quantity',
        'responsible_user_id', 'source_issue_movement_id', 'created_by_user_id', 'comment',
        'created_at', 'completed_at'
    ]
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
