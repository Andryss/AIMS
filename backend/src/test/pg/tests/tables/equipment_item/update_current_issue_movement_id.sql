-- @name UPDATE связывает экземпляр с заявкой на выдачу
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_item
-- @feature Учёт оборудования
-- @object public.equipment_item

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_tender(:user_id) AS tender_id \gset

INSERT INTO public.equipment_item (type, model, serial_number, status, source_tender_id)
VALUES ('NEURALYZER', 'M1', 'DB-SN-1', 'AVAILABLE', :tender_id)
RETURNING id AS row_id \gset

SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_equipment_movement(:incident_id, :user_id) AS movement_id \gset

SELECT to_jsonb(r) AS row_before FROM public.equipment_item r WHERE id = :row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.equipment_item WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Изменение поля current_issue_movement_id',
    format($$
        UPDATE public.equipment_item
        SET current_issue_movement_id = %s
        WHERE id = %s
    $$, :movement_id, :row_id)
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Изменилось только поле current_issue_movement_id',
    format($$SELECT * FROM public.equipment_item WHERE id = %s$$, :row_id),
    jsonb_build_array(
        :'row_before'::jsonb || jsonb_build_object('current_issue_movement_id', :movement_id::bigint)
    )
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
