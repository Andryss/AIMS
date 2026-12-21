-- @name INSERT в user_role отклоняет повторное значение user_id и role_id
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

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.user_role WHERE user_id = %s AND role_id = %s$$, :user_id, :role_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Составной ключ запрещает повторное назначение',
    format($$
        INSERT INTO public.user_role (user_id, role_id)
        VALUES (%s, %s)
    $$, :user_id, :role_id),
    '23505'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Исходное назначение сохранилось',
    format($$SELECT count(*) AS rows FROM public.user_role WHERE user_id = %s AND role_id = %s$$, :user_id, :role_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
