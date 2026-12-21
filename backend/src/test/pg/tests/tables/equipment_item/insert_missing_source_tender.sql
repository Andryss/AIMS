-- @name INSERT в equipment_item отклоняет ссылку source_tender_id на отсутствующую запись tender
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_item
-- @feature Учёт оборудования
-- @object public.equipment_item

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT count(*) AS count_before FROM public.equipment_item \gset

SELECT * FROM test_support.snapshot(
    'Количество записей до действия',
    $$SELECT count(*) AS total FROM public.equipment_item$$
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка source_tender_id на несуществующую запись отклонена',
    $$
        INSERT INTO public.equipment_item (type, model, serial_number, status, source_tender_id)
        VALUES ('NEURALYZER', 'M1', 'DB-SN-1', 'AVAILABLE', -1)
    $$,
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Число записей не изменилось',
    $$SELECT count(*) AS total FROM public.equipment_item$$,
    jsonb_build_array(jsonb_build_object('total', :count_before::bigint))
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
