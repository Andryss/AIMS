-- @name INSERT связывает role и permission
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы role_permission
-- @feature Управление доступом
-- @object public.role_permission

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_role() AS role_id \gset
SELECT test_support.create_permission() AS permission_id \gset

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Создание связи',
    format($$
        INSERT INTO public.role_permission (role_id, permission_id)
        VALUES (%s, %s)
    $$, :role_id, :permission_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Назначение сохранено',
    format($$
        SELECT count(*) AS rows FROM public.role_permission WHERE role_id = %s AND permission_id = %s
    $$, :role_id, :permission_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
