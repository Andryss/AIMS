-- @name INSERT связывает комментарий с автором и инцидентом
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

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Добавление записи в incident_comment',
    format($$
        INSERT INTO public.incident_comment (incident_id, author_user_id, text)
        VALUES (%s, %s, 'Осмотр')
    $$, :incident_id, :other_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Поля и значения по умолчанию сохранены',
    format($$
        SELECT id > 0 AS generated,
               incident_id = %s AS linked,
               author_user_id = %s AS author,
               created_at = now() AS stamped
        FROM public.incident_comment
        WHERE text = 'Осмотр'
    $$, :incident_id, :other_id),
    '[{"generated": true, "linked": true, "author": true, "stamped": true}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
