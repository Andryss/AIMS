-- @name INSERT в equipment_movement отклоняет ссылку source_issue_movement_id на отсутствующую запись equipment_movement
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_movement
-- @feature Учёт оборудования
-- @object public.equipment_movement

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset

SELECT count(*) AS count_before FROM public.equipment_movement \gset

SELECT * FROM test_support.snapshot(
    'Количество записей до действия',
    $$SELECT count(*) AS total FROM public.equipment_movement$$
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка source_issue_movement_id на несуществующую запись отклонена',
    format($$
        INSERT INTO public.equipment_movement (
            operation, status, incident_id, equipment_type, quantity, created_by_user_id,
            source_issue_movement_id
        )
        VALUES ('ISSUE', 'PENDING', %s, 'NEURALYZER', 1, %s, -1)
    $$, :incident_id, :other_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Число записей не изменилось',
    $$SELECT count(*) AS total FROM public.equipment_movement$$,
    jsonb_build_array(jsonb_build_object('total', :count_before::bigint))
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
