-- @name INSERT в incident отклоняет ссылку monitoring_alert_id на отсутствующую запись monitoring_alert
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы incident
-- @feature Управление инцидентами
-- @object public.incident

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset

SELECT count(*) AS count_before FROM public.incident \gset

SELECT * FROM test_support.snapshot(
    'Количество записей до действия',
    $$SELECT count(*) AS total FROM public.incident$$
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка monitoring_alert_id на несуществующую запись отклонена',
    format($$
        INSERT INTO public.incident (
            status, event_type, location, detected_at, description, created_by_user_id,
            monitoring_alert_id
        )
        VALUES (
            'DRAFT', 'UNIDENTIFIED_SIGHTING', 'Сектор 7', localtimestamp, 'Сигнал',
            %s, -1
        )
    $$, :user_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Число записей не изменилось',
    $$SELECT count(*) AS total FROM public.incident$$,
    jsonb_build_array(jsonb_build_object('total', :count_before::bigint))
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
