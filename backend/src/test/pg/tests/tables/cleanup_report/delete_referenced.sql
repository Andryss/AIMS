-- @name DELETE отклоняется, пока инцидент ссылается на отчёт
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы cleanup_report
-- @feature Устранение последствий
-- @object public.cleanup_report

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(3);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset

INSERT INTO public.cleanup_report (incident_id, description, created_by_user_id)
VALUES (:incident_id, 'Осмотр', :user_id)
RETURNING id AS row_id \gset

UPDATE public.incident SET cleanup_report_id = :row_id WHERE id = :incident_id;

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.cleanup_report WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Инцидент ссылается на отчёт',
    format($$DELETE FROM public.cleanup_report WHERE id = %s$$, :row_id),
    '23503'
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Отчёт по инциденту сохранён',
    format($$
        SELECT count(*) AS rows FROM public.cleanup_report WHERE id = %s AND incident_id = %s
    $$, :row_id, :incident_id),
    '[{"rows": 1}]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Ссылка на отчёт сохранена',
    format($$
        SELECT count(*) AS rows FROM public.incident WHERE id = %s AND cleanup_report_id = %s
    $$, :incident_id, :row_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
