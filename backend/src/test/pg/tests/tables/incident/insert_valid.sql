-- @name INSERT создаёт черновик без исполнителей и вложений
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы incident
-- @feature Управление инцидентами
-- @object public.incident

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Добавление записи в incident',
    format($$
        INSERT INTO public.incident (
            status, event_type, location, detected_at, description, created_by_user_id
        )
        VALUES ('DRAFT', 'UNIDENTIFIED_SIGHTING', 'Сектор 7', localtimestamp, 'Сигнал', %s)
    $$, :user_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Поля и значения по умолчанию сохранены',
    $$
        SELECT id > 0 AS generated,
               status,
               attachment_file_ids,
               executor_user_ids,
               responsible_user_id,
               created_at = localtimestamp AND updated_at = localtimestamp AS stamped
        FROM public.incident
        WHERE location = 'Сектор 7'
    $$,
    '[
        {
            "generated": true,
            "status": "DRAFT",
            "attachment_file_ids": [],
            "executor_user_ids": [],
            "responsible_user_id": null,
            "stamped": true
        }
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
