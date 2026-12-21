-- @name UPDATE назначает получателя оборудования
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_movement
-- @feature Учёт оборудования
-- @object public.equipment_movement

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset

INSERT INTO public.equipment_movement (
    operation, status, incident_id, equipment_type, quantity, created_by_user_id
)
VALUES ('ISSUE', 'PENDING', :incident_id, 'NEURALYZER', 1, :other_id)
RETURNING id AS row_id \gset

SELECT to_jsonb(r) AS row_before FROM public.equipment_movement r WHERE id = :row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.equipment_movement WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Изменение поля responsible_user_id',
    format($$
        UPDATE public.equipment_movement
        SET responsible_user_id = %s
        WHERE id = %s
    $$, :user_id, :row_id)
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Изменилось только поле responsible_user_id',
    format($$SELECT * FROM public.equipment_movement WHERE id = %s$$, :row_id),
    jsonb_build_array(
        :'row_before'::jsonb || jsonb_build_object('responsible_user_id', :user_id::bigint)
    )
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
