-- @name DELETE отчёта сохраняет инцидент и автора
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы cleanup_report
-- @feature Устранение последствий
-- @object public.cleanup_report

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(3);

-- Подготовка данных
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

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Удаление зависимой записи',
    format($$DELETE FROM public.cleanup_report WHERE id = %s$$, :row_id)
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Запись удалена',
    format($$SELECT * FROM public.cleanup_report WHERE id = %s$$, :row_id),
    '[]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Запись в incident сохранена',
    format($$SELECT count(*) AS rows FROM public.incident WHERE id = %s$$, :incident_id),
    '[{"rows": 1}]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Запись в app_user сохранена',
    format($$SELECT count(*) AS rows FROM public.app_user WHERE id = %s$$, :other_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
