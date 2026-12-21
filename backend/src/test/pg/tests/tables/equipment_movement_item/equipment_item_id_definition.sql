-- @name equipment_movement_item.equipment_item_id имеет ожидаемые свойства
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_movement_item
-- @feature Учёт оборудования
-- @object public.equipment_movement_item

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.column_is(
    'Тип, допустимость NULL и значение по умолчанию',
    'equipment_movement_item',
    'equipment_item_id',
    'bigint',
    false,
    NULL
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
