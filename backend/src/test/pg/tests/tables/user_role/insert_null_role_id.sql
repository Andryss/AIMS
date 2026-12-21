-- @name INSERT с NULL в user_role.role_id отклоняется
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
    'Поле role_id обязательно',
    format($$
        INSERT INTO public.user_role (user_id, role_id)
        VALUES (%s, NULL)
    $$, :user_id),
    '23502'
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
