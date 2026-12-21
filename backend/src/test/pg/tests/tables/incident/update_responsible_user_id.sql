-- @name UPDATE назначает ответственного за инцидент
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы incident
-- @feature Управление инцидентами
-- @object public.incident

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset

INSERT INTO public.incident (
    status, event_type, location, detected_at, description, created_by_user_id
)
VALUES ('DRAFT', 'UNIDENTIFIED_SIGHTING', 'Сектор 7', localtimestamp, 'Сигнал', :user_id)
RETURNING id AS row_id \gset

SELECT test_support.create_app_user('db-other') AS other_id \gset

SELECT to_jsonb(r) AS row_before FROM public.incident r WHERE id = :row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.incident WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Изменение поля responsible_user_id',
    format($$
        UPDATE public.incident
        SET responsible_user_id = %s
        WHERE id = %s
    $$, :other_id, :row_id)
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Изменилось только поле responsible_user_id',
    format($$SELECT * FROM public.incident WHERE id = %s$$, :row_id),
    jsonb_build_array(
        :'row_before'::jsonb || jsonb_build_object('responsible_user_id', :other_id::bigint)
    )
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
