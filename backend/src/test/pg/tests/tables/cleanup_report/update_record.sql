-- @name UPDATE добавляет вложения к отчёту об устранении последствий
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы cleanup_report
-- @feature Устранение последствий
-- @object public.cleanup_report

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset

INSERT INTO public.cleanup_report (incident_id, description, created_by_user_id)
VALUES (:incident_id, 'Сектор очищен', :other_id)
RETURNING id AS row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.cleanup_report WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Изменение записи',
    format($$
        UPDATE public.cleanup_report
        SET attachment_file_ids = '[10, 11]'
        WHERE id = %s
    $$, :row_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Изменения сохранены у исходной записи',
    format($$
        SELECT attachment_file_ids, incident_id = %s AS linked
        FROM public.cleanup_report
        WHERE id = %s
    $$, :incident_id, :row_id),
    '[{"attachment_file_ids": [10, 11], "linked": true}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
