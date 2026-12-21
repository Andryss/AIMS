-- @name DELETE роли каскадно снимает привязки разрешений
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы role
-- @feature Управление доступом
-- @object public.role

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(3);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_role() AS row_id \gset
SELECT test_support.create_permission() AS permission_id \gset

INSERT INTO public.role_permission (role_id, permission_id)
VALUES (:row_id, :permission_id);

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.role WHERE id = %s$$, :row_id)
);

SELECT * FROM test_support.snapshot(
    'Назначения в role_permission',
    format($$SELECT * FROM public.role_permission WHERE role_id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Удаление роли',
    format($$DELETE FROM public.role WHERE id = %s$$, :row_id)
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Запись удалена',
    format($$SELECT * FROM public.role WHERE id = %s$$, :row_id),
    '[]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Связь в role_permission удалена',
    format($$SELECT * FROM public.role_permission WHERE role_id = %s$$, :row_id),
    '[]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Связанная запись в permission сохранена',
    format($$SELECT count(*) AS rows FROM public.permission WHERE id = %s$$, :permission_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
