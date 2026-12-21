-- @name UPDATE в notification отклоняет ссылку recipient_user_id на отсутствующую запись app_user
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы notification
-- @feature Уведомления
-- @object public.notification

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset

INSERT INTO public.notification (recipient_user_id, message)
VALUES (:user_id, 'Назначен исполнитель')
RETURNING id AS row_id \gset

SELECT to_jsonb(r) AS row_before FROM public.notification r WHERE id = :row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.notification WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка recipient_user_id на несуществующую запись отклонена',
    format($$
        UPDATE public.notification
        SET recipient_user_id = -1
        WHERE id = %s
    $$, :row_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Все поля и ссылки исходной записи сохранены',
    format($$SELECT * FROM public.notification WHERE id = %s$$, :row_id),
    jsonb_build_array(:'row_before'::jsonb)
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
