-- @name UPDATE изменяет время обновления заявки
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы detention_request
-- @feature Задержание
-- @object public.detention_request

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_alien() AS alien_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset

INSERT INTO public.detention_request (
    incident_id, subject_name, subject_description, alien_id, duration_days, status,
    created_by_user_id, updated_at
)
VALUES (:incident_id, 'Орион', 'Свидетель', :alien_id, 3, 'NEW', :other_id, now())
RETURNING id AS row_id \gset

SELECT to_jsonb(r) AS row_before FROM public.detention_request r WHERE id = :row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.detention_request WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Изменение поля updated_at',
    format($$
        UPDATE public.detention_request
        SET updated_at = now() + interval '1 minute'
        WHERE id = %s
    $$, :row_id)
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Изменилось только поле updated_at',
    format($$SELECT * FROM public.detention_request WHERE id = %s$$, :row_id),
    jsonb_build_array(
        :'row_before'::jsonb || jsonb_build_object('updated_at', transaction_timestamp() + interval '60 seconds')
    )
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
