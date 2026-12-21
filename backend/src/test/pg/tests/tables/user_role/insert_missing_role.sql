-- @name INSERT в user_role отклоняет ссылку role_id на отсутствующую запись role
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы user_role
-- @feature Управление доступом
-- @object public.user_role

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset

SELECT count(*) AS count_before FROM public.user_role \gset

SELECT * FROM test_support.snapshot(
    'Количество записей до действия',
    $$SELECT count(*) AS total FROM public.user_role$$
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка role_id на несуществующую запись отклонена',
    format($$
        INSERT INTO public.user_role (user_id, role_id)
        VALUES (%s, -1)
    $$, :user_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Число записей не изменилось',
    $$SELECT count(*) AS total FROM public.user_role$$,
    jsonb_build_array(jsonb_build_object('total', :count_before::bigint))
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
