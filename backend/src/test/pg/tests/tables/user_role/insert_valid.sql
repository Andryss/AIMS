-- @name INSERT связывает app_user и role
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы user_role
-- @feature Управление доступом
-- @object public.user_role

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_role() AS role_id \gset

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Создание связи',
    format($$
        INSERT INTO public.user_role (user_id, role_id)
        VALUES (%s, %s)
    $$, :user_id, :role_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Назначение сохранено',
    format($$SELECT count(*) AS rows FROM public.user_role WHERE user_id = %s AND role_id = %s$$, :user_id, :role_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
