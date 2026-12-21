-- @name INSERT создаёт непрочитанное уведомление без связанных объектов
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы notification
-- @feature Уведомления
-- @object public.notification

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Добавление записи в notification',
    format($$
        INSERT INTO public.notification (recipient_user_id, message)
        VALUES (%s, 'Назначен исполнитель')
    $$, :user_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Поля и значения по умолчанию сохранены',
    format($$
        SELECT id > 0 AS generated,
               recipient_user_id = %s AS recipient,
               related_entities,
               read_at,
               created_at = now() AS stamped
        FROM public.notification
        WHERE message = 'Назначен исполнитель'
    $$, :user_id),
    '[
        {
            "generated": true,
            "recipient": true,
            "related_entities": [],
            "read_at": null,
            "stamped": true
        }
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
