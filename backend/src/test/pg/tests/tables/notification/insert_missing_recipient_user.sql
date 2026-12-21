-- @name INSERT в notification отклоняет ссылку recipient_user_id на отсутствующую запись app_user
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы notification
-- @feature Уведомления
-- @object public.notification

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT count(*) AS count_before FROM public.notification \gset

SELECT * FROM test_support.snapshot(
    'Количество записей до действия',
    $$SELECT count(*) AS total FROM public.notification$$
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка recipient_user_id на несуществующую запись отклонена',
    $$
        INSERT INTO public.notification (recipient_user_id, message)
        VALUES (-1, 'Назначен исполнитель')
    $$,
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Число записей не изменилось',
    $$SELECT count(*) AS total FROM public.notification$$,
    jsonb_build_array(jsonb_build_object('total', :count_before::bigint))
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
