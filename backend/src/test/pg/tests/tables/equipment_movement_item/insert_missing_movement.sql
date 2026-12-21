-- @name INSERT в equipment_movement_item отклоняет ссылку movement_id на отсутствующую запись equipment_movement
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_movement_item
-- @feature Учёт оборудования
-- @object public.equipment_movement_item

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_equipment_item() AS item_id \gset

SELECT count(*) AS count_before FROM public.equipment_movement_item \gset

SELECT * FROM test_support.snapshot(
    'Количество записей до действия',
    $$SELECT count(*) AS total FROM public.equipment_movement_item$$
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка movement_id на несуществующую запись отклонена',
    format($$
        INSERT INTO public.equipment_movement_item (movement_id, equipment_item_id)
        VALUES (-1, %s)
    $$, :item_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Число записей не изменилось',
    $$SELECT count(*) AS total FROM public.equipment_movement_item$$,
    jsonb_build_array(jsonb_build_object('total', :count_before::bigint))
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
