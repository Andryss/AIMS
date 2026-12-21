-- @name UPDATE отмечает уведомление прочитанным
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы notification
-- @feature Уведомления
-- @object public.notification

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset

INSERT INTO public.notification (recipient_user_id, message)
VALUES (:user_id, 'Назначен исполнитель')
RETURNING id AS row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.notification WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Изменение записи',
    format($$
        UPDATE public.notification
        SET read_at = now()
        WHERE id = %s
    $$, :row_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Изменения сохранены у исходной записи',
    format($$
        SELECT read_at = now() AS is_read, message, recipient_user_id = %s AS recipient
        FROM public.notification
        WHERE id = %s
    $$, :user_id, :row_id),
    '[{"is_read": true, "message": "Назначен исполнитель", "recipient": true}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
