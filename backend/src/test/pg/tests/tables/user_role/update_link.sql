-- @name UPDATE заменяет role_id в составном ключе user_role
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы user_role
-- @feature Управление доступом
-- @object public.user_role

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_role() AS role_id \gset

INSERT INTO public.user_role (user_id, role_id)
VALUES (:user_id, :role_id);
SELECT test_support.create_role('DB_LEAD') AS new_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.user_role WHERE user_id = %s AND role_id = %s$$, :user_id, :role_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Переназначение связи',
    format($$UPDATE public.user_role SET role_id = %s WHERE user_id = %s AND role_id = %s$$, :new_id, :user_id, :role_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Старая связь отсутствует',
    format($$SELECT * FROM public.user_role WHERE user_id = %s AND role_id = %s$$, :user_id, :role_id),
    '[]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Новая связь сохранена',
    format($$SELECT count(*) AS rows FROM public.user_role WHERE user_id = %s AND role_id = %s$$, :user_id, :new_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
