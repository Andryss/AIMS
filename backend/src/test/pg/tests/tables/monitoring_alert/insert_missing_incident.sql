-- @name INSERT в monitoring_alert отклоняет ссылку incident_id на отсутствующую запись incident
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы monitoring_alert
-- @feature Мониторинг инцидентов
-- @object public.monitoring_alert

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT count(*) AS count_before FROM public.monitoring_alert \gset

SELECT * FROM test_support.snapshot(
    'Количество записей до действия',
    $$SELECT count(*) AS total FROM public.monitoring_alert$$
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка incident_id на несуществующую запись отклонена',
    $$
        INSERT INTO public.monitoring_alert (
            external_event_id, source_system, status, event_type, location, detected_at,
            description, raw_payload, incident_id
        )
        VALUES (
            'db-event', 'Radar', 'NEW', 'UNIDENTIFIED_SIGHTING', 'Сектор 7', localtimestamp,
            'Сигнал', '{"signal":1}', -1
        )
    $$,
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Число записей не изменилось',
    $$SELECT count(*) AS total FROM public.monitoring_alert$$,
    jsonb_build_array(jsonb_build_object('total', :count_before::bigint))
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
