-- @name UPDATE меняет текст комментария без смены автора и инцидента
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы incident_comment
-- @feature Управление инцидентами
-- @object public.incident_comment

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset

INSERT INTO public.incident_comment (incident_id, author_user_id, text)
VALUES (:incident_id, :other_id, 'Осмотр')
RETURNING id AS row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.incident_comment WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Изменение записи',
    format($$
        UPDATE public.incident_comment
        SET text = 'Осмотр завершён'
        WHERE id = %s
    $$, :row_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Изменения сохранены у исходной записи',
    format($$
        SELECT text, incident_id = %s AS linked, author_user_id = %s AS author
        FROM public.incident_comment
        WHERE id = %s
    $$, :incident_id, :other_id, :row_id),
    '[{"text": "Осмотр завершён", "linked": true, "author": true}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
