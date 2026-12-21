-- @name UPDATE в user_role отклоняет ссылку user_id на отсутствующую запись app_user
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
SELECT test_support.create_role() AS role_id \gset

INSERT INTO public.user_role (user_id, role_id)
VALUES (:user_id, :role_id);

SELECT to_jsonb(r) AS row_before FROM public.user_role r WHERE user_id = :user_id AND role_id = :role_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.user_role WHERE user_id = %s AND role_id = %s$$, :user_id, :role_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка user_id на несуществующую запись отклонена',
    format($$
        UPDATE public.user_role
        SET user_id = -1
        WHERE user_id = %s AND role_id = %s
    $$, :user_id, :role_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Все поля и ссылки исходной записи сохранены',
    format($$SELECT * FROM public.user_role WHERE user_id = %s AND role_id = %s$$, :user_id, :role_id),
    jsonb_build_array(:'row_before'::jsonb)
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
