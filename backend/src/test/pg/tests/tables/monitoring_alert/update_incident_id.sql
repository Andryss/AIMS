-- @name UPDATE привязывает событие мониторинга к инциденту
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы monitoring_alert
-- @feature Мониторинг инцидентов
-- @object public.monitoring_alert

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

INSERT INTO public.monitoring_alert (
    external_event_id, source_system, status, event_type, location, detected_at,
    description, raw_payload
)
VALUES (
    'db-event', 'Radar', 'NEW', 'UNIDENTIFIED_SIGHTING', 'Сектор 7', localtimestamp,
    'Сигнал', '{"signal":1}'
)
RETURNING id AS row_id \gset

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset

SELECT to_jsonb(r) AS row_before FROM public.monitoring_alert r WHERE id = :row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.monitoring_alert WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Изменение поля incident_id',
    format($$
        UPDATE public.monitoring_alert
        SET incident_id = %s
        WHERE id = %s
    $$, :incident_id, :row_id)
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Изменилось только поле incident_id',
    format($$SELECT * FROM public.monitoring_alert WHERE id = %s$$, :row_id),
    jsonb_build_array(
        :'row_before'::jsonb || jsonb_build_object('incident_id', :incident_id::bigint)
    )
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
