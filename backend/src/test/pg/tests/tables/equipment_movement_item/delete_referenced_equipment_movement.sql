-- @name DELETE из equipment_movement отклоняется при наличии ссылки из equipment_movement_item
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_movement_item
-- @feature Учёт оборудования
-- @object public.equipment_movement_item

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(3);

-- Подготовка данных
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

SELECT to_jsonb(r) AS row_before FROM public.equipment_movement_item r WHERE id = :row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.equipment_movement_item WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Нельзя удалить заявку на оборудование',
    format($$DELETE FROM public.equipment_movement WHERE id = %s$$, :movement_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'После отказа все поля и ссылки исходной записи сохранены',
    format($$SELECT * FROM public.equipment_movement_item WHERE id = %s$$, :row_id),
    jsonb_build_array(:'row_before'::jsonb)
);

SELECT * FROM test_support.query_is(
    'Запись в equipment_movement сохранена',
    format($$SELECT count(*) AS rows FROM public.equipment_movement WHERE id = %s$$, :movement_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
