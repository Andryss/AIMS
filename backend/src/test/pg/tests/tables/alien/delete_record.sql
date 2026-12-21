-- @name DELETE записи базы знаний возможен после снятия ссылки из инцидента
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы alien
-- @feature База знаний об инопланетянах
-- @object public.alien

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

INSERT INTO public.alien (name, description, threat_level, classification_key)
VALUES ('Орион', 'Наблюдение', 1, 'orion')
RETURNING id AS row_id \gset
SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset

UPDATE public.incident SET alien_id = :row_id WHERE id = :incident_id;

UPDATE public.incident SET alien_id = NULL WHERE id = :incident_id;

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.alien WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Удаление записи после снятия связи',
    format($$DELETE FROM public.alien WHERE id = %s$$, :row_id)
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Запись удалена',
    format($$SELECT * FROM public.alien WHERE id = %s$$, :row_id),
    '[]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Инцидент сохранён без ссылки',
    format($$SELECT count(*) AS rows FROM public.incident WHERE id = %s AND alien_id IS NULL$$, :incident_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
