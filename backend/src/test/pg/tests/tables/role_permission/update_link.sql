-- @name UPDATE заменяет permission_id в составном ключе role_permission
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы role_permission
-- @feature Управление доступом
-- @object public.role_permission

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_role() AS role_id \gset
SELECT test_support.create_permission() AS permission_id \gset

INSERT INTO public.role_permission (role_id, permission_id)
VALUES (:role_id, :permission_id);
SELECT test_support.create_permission('DB_WRITE') AS new_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.role_permission WHERE role_id = %s AND permission_id = %s$$, :role_id, :permission_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Переназначение связи',
    format($$
        UPDATE public.role_permission SET permission_id = %s WHERE role_id = %s AND permission_id = %s
    $$, :new_id, :role_id, :permission_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Старая связь отсутствует',
    format($$SELECT * FROM public.role_permission WHERE role_id = %s AND permission_id = %s$$, :role_id, :permission_id),
    '[]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Новая связь сохранена',
    format($$
        SELECT count(*) AS rows FROM public.role_permission WHERE role_id = %s AND permission_id = %s
    $$, :role_id, :new_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
