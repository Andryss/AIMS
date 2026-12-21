-- @name INSERT в detention_request отклоняет ссылку incident_id на отсутствующую запись incident
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы detention_request
-- @feature Задержание
-- @object public.detention_request

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_alien() AS alien_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset

SELECT count(*) AS count_before FROM public.detention_request \gset

SELECT * FROM test_support.snapshot(
    'Количество записей до действия',
    $$SELECT count(*) AS total FROM public.detention_request$$
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка incident_id на несуществующую запись отклонена',
    format($$
        INSERT INTO public.detention_request (
            incident_id, subject_name, subject_description, alien_id, duration_days, status,
            created_by_user_id, updated_at
        )
        VALUES (-1, 'Орион', 'Свидетель', %s, 3, 'NEW', %s, now())
    $$, :alien_id, :other_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Число записей не изменилось',
    $$SELECT count(*) AS total FROM public.detention_request$$,
    jsonb_build_array(jsonb_build_object('total', :count_before::bigint))
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
