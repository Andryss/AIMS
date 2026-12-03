-- @name UPDATE на занятый login отклоняется
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы app_user
-- @feature Управление пользователями
-- @object public.app_user

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(3);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset

SELECT
    to_jsonb(u) AS user_before
FROM
    public.app_user u
WHERE
    id = :user_id \gset

SELECT test_support.create_app_user(login => 'occupied-login', password_hash => 'owner-hash') AS occupied_user_id \gset

SELECT * FROM test_support.snapshot(
    'Пользователи до действия',
    $$
        SELECT
            *
        FROM
            public.app_user
        ORDER BY
            id
    $$
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Получен SQLSTATE UNIQUE',
    format('UPDATE public.app_user SET login = %L WHERE id = %s', 'occupied-login', :user_id::bigint),
    '23505'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Исходный пользователь сохранился полностью',
    format('SELECT * FROM public.app_user WHERE id = %s', :user_id::bigint),
    jsonb_build_array(:'user_before'::jsonb)
);

SELECT * FROM test_support.query_is(
    'Владелец занятого login сохранился',
    $$
        SELECT
            login,
            password_hash
        FROM
            public.app_user
        WHERE
            login = 'occupied-login'
    $$,
    '[
        {
            "login": "occupied-login",
            "password_hash": "owner-hash"
        }
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
