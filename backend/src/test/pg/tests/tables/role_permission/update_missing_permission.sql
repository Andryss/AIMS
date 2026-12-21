-- @name UPDATE в role_permission отклоняет ссылку permission_id на отсутствующую запись permission
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы role_permission
-- @feature Управление доступом
-- @object public.role_permission

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_role() AS role_id \gset
SELECT test_support.create_permission() AS permission_id \gset

INSERT INTO public.role_permission (role_id, permission_id)
VALUES (:role_id, :permission_id);

SELECT to_jsonb(r) AS row_before FROM public.role_permission r WHERE role_id = :role_id AND permission_id = :permission_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.role_permission WHERE role_id = %s AND permission_id = %s$$, :role_id, :permission_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка permission_id на несуществующую запись отклонена',
    format($$
        UPDATE public.role_permission
        SET permission_id = -1
        WHERE role_id = %s AND permission_id = %s
    $$, :role_id, :permission_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Все поля и ссылки исходной записи сохранены',
    format($$SELECT * FROM public.role_permission WHERE role_id = %s AND permission_id = %s$$, :role_id, :permission_id),
    jsonb_build_array(:'row_before'::jsonb)
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
