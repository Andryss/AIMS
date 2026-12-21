-- @name equipment_movement_item содержит ожидаемый набор колонок
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_movement_item
-- @feature Учёт оборудования
-- @object public.equipment_movement_item

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.table_columns_are(
    'Состав и порядок колонок', 'equipment_movement_item',
    ARRAY[
        'id', 'movement_id', 'equipment_item_id'
    ]
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
