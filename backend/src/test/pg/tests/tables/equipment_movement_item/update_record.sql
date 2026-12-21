-- @name UPDATE заменяет экземпляр в заявке на оборудование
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

INSERT INTO public.equipment_movement_item (movement_id, equipment_item_id)
VALUES (:movement_id, :item_id)
RETURNING id AS row_id \gset
SELECT test_support.create_equipment_item('DB-SN-2') AS second_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.equipment_movement_item WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Изменение записи',
    format($$
        UPDATE public.equipment_movement_item
        SET equipment_item_id = %s
        WHERE id = %s
    $$, :second_id, :row_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Изменения сохранены у исходной записи',
    format($$
        SELECT movement_id = %s AS linked, equipment_item_id = %s AS replaced
        FROM public.equipment_movement_item
        WHERE id = %s
    $$, :movement_id, :second_id, :row_id),
    '[{"linked": true, "replaced": true}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
