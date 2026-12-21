-- @name UPDATE в monitoring_alert отклоняет ссылку incident_id на отсутствующую запись incident
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы monitoring_alert
-- @feature Мониторинг инцидентов
-- @object public.monitoring_alert

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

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

SELECT to_jsonb(r) AS row_before FROM public.monitoring_alert r WHERE id = :row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.monitoring_alert WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка incident_id на несуществующую запись отклонена',
    format($$
        UPDATE public.monitoring_alert
        SET incident_id = -1
        WHERE id = %s
    $$, :row_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Все поля и ссылки исходной записи сохранены',
    format($$SELECT * FROM public.monitoring_alert WHERE id = %s$$, :row_id),
    jsonb_build_array(:'row_before'::jsonb)
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
