-- @name DELETE из incident отклоняется при наличии ссылки из monitoring_alert
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы monitoring_alert
-- @feature Мониторинг инцидентов
-- @object public.monitoring_alert

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(3);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_monitoring_alert() AS row_id \gset
SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset

UPDATE public.monitoring_alert SET incident_id = :incident_id WHERE id = :row_id;

SELECT to_jsonb(r) AS row_before FROM public.monitoring_alert r WHERE id = :row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.monitoring_alert WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Нельзя удалить связанный инцидент',
    format($$DELETE FROM public.incident WHERE id = %s$$, :incident_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'После отказа все поля и ссылки исходной записи сохранены',
    format($$SELECT * FROM public.monitoring_alert WHERE id = %s$$, :row_id),
    jsonb_build_array(:'row_before'::jsonb)
);

SELECT * FROM test_support.query_is(
    'Запись в incident сохранена',
    format($$SELECT count(*) AS rows FROM public.incident WHERE id = %s$$, :incident_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
