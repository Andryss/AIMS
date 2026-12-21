-- @name DELETE пользователя снимает только его роли
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы user_role
-- @feature Управление доступом
-- @object public.user_role

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(3);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset
SELECT test_support.create_role() AS role_id \gset

INSERT INTO public.user_role (user_id, role_id)
VALUES (:user_id, :role_id), (:other_id, :role_id);

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.user_role WHERE role_id = %s$$, :role_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Удаление первого пользователя',
    format($$DELETE FROM public.app_user WHERE id = %s$$, :user_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Назначение удалённого пользователя снято',
    format($$SELECT * FROM public.user_role WHERE user_id = %s$$, :user_id),
    '[]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Роль по-прежнему назначена второму пользователю',
    format($$SELECT count(*) AS rows FROM public.user_role WHERE user_id = %s AND role_id = %s$$, :other_id, :role_id),
    '[{"rows": 1}]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Роль сохранена',
    format($$SELECT count(*) AS rows FROM public.role WHERE id = %s$$, :role_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
