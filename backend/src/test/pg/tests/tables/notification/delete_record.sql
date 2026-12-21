-- @name DELETE уведомления сохраняет получателя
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

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.notification WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Удаление зависимой записи',
    format($$DELETE FROM public.notification WHERE id = %s$$, :row_id)
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Запись удалена',
    format($$SELECT * FROM public.notification WHERE id = %s$$, :row_id),
    '[]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Запись в app_user сохранена',
    format($$SELECT count(*) AS rows FROM public.app_user WHERE id = %s$$, :user_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
