-- @name INSERT с NULL в role_permission.role_id отклоняется
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы role_permission
-- @feature Управление доступом
-- @object public.role_permission

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_permission() AS permission_id \gset

SELECT count(*) AS count_before FROM public.role_permission \gset

SELECT * FROM test_support.snapshot(
    'Количество записей до действия',
    $$SELECT count(*) AS total FROM public.role_permission$$
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Поле role_id обязательно',
    format($$
        INSERT INTO public.role_permission (role_id, permission_id)
        VALUES (NULL, %s)
    $$, :permission_id),
    '23502'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Число записей не изменилось',
    $$SELECT count(*) AS total FROM public.role_permission$$,
    jsonb_build_array(jsonb_build_object('total', :count_before::bigint))
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
