-- @name UPDATE не позволяет связать два инцидента с одним событием мониторинга
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы incident
-- @feature Управление инцидентами
-- @object public.incident

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(3);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS second_id \gset
SELECT test_support.create_monitoring_alert() AS alert_id \gset

UPDATE public.incident SET monitoring_alert_id = :alert_id WHERE id = :incident_id;

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.incident WHERE created_by_user_id = %s$$, :user_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Повторная ссылка на событие запрещена',
    format($$UPDATE public.incident SET monitoring_alert_id = %s WHERE id = %s$$, :alert_id, :second_id),
    '23505'
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Первый инцидент сохранил ссылку',
    format($$
        SELECT count(*) AS rows FROM public.incident WHERE id = %s AND monitoring_alert_id = %s
    $$, :incident_id, :alert_id),
    '[{"rows": 1}]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Второй инцидент остался без ссылки',
    format($$
        SELECT count(*) AS rows FROM public.incident WHERE id = %s AND monitoring_alert_id IS NULL
    $$, :second_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
