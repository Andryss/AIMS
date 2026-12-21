-- @name DELETE разрешения каскадно снимает назначения
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы permission
-- @feature Управление доступом
-- @object public.permission

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(3);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_permission() AS row_id \gset
SELECT test_support.create_role() AS role_id \gset

INSERT INTO public.role_permission (role_id, permission_id)
VALUES (:role_id, :row_id);

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.permission WHERE id = %s$$, :row_id)
);

SELECT * FROM test_support.snapshot(
    'Назначения в role_permission',
    format($$SELECT * FROM public.role_permission WHERE permission_id = %s$$, :row_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Удаление разрешения',
    format($$DELETE FROM public.permission WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Запись удалена',
    format($$SELECT * FROM public.permission WHERE id = %s$$, :row_id),
    '[]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Связь в role_permission удалена',
    format($$SELECT * FROM public.role_permission WHERE permission_id = %s$$, :row_id),
    '[]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Связанная запись в role сохранена',
    format($$SELECT count(*) AS rows FROM public.role WHERE id = %s$$, :role_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
