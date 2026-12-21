-- @name INSERT добавляет экземпляр оборудования в заявку
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_movement_item
-- @feature Учёт оборудования
-- @object public.equipment_movement_item

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_equipment_movement(:incident_id, :user_id) AS movement_id \gset
SELECT test_support.create_equipment_item() AS item_id \gset

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Добавление записи в equipment_movement_item',
    format($$
        INSERT INTO public.equipment_movement_item (movement_id, equipment_item_id)
        VALUES (%s, %s)
    $$, :movement_id, :item_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Поля и значения по умолчанию сохранены',
    format($$
        SELECT id > 0 AS generated, movement_id = %s AS linked
        FROM public.equipment_movement_item
        WHERE equipment_item_id = %s
    $$, :movement_id, :item_id),
    '[{"generated": true, "linked": true}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
