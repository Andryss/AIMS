-- @name INSERT с NULL в tender.created_at отклоняется
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы tender
-- @feature Закупка оборудования
-- @object public.tender

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_equipment_movement(:incident_id, :user_id) AS movement_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset

SELECT count(*) AS count_before FROM public.tender \gset

SELECT * FROM test_support.snapshot(
    'Количество записей до действия',
    $$SELECT count(*) AS total FROM public.tender$$
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Поле created_at обязательно',
    format($$
        INSERT INTO public.tender (
            equipment_type, quantity, incident_id, equipment_movement_id, status,
            created_by_user_id, created_at
        )
        VALUES ('NEURALYZER', 2, %s, %s, 'NEED', %s, NULL)
    $$, :incident_id, :movement_id, :other_id),
    '23502'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Число записей не изменилось',
    $$SELECT count(*) AS total FROM public.tender$$,
    jsonb_build_array(jsonb_build_object('total', :count_before::bigint))
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
