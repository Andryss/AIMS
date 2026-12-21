-- @name INSERT отклоняет второй отчёт по одному инциденту
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы cleanup_report
-- @feature Устранение последствий
-- @object public.cleanup_report

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset

INSERT INTO public.cleanup_report (incident_id, description, created_by_user_id)
VALUES (:incident_id, 'Осмотр', :user_id)
RETURNING id AS row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.cleanup_report WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Сработало ограничение уникальности',
    format($$
        INSERT INTO public.cleanup_report (incident_id, description, created_by_user_id)
        VALUES (%s, 'Осмотр', %s)
    $$, :incident_id, :user_id),
    '23505'
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Осталась одна запись с этим ключом',
    format($$SELECT count(*) AS rows FROM public.cleanup_report WHERE incident_id = %s$$, :incident_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
