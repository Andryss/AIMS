-- @name UPDATE заменяет снимок, сохраняя ссылку на сущность
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы entity_history
-- @feature История изменений
-- @object public.entity_history

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset

INSERT INTO public.entity_history (entity_type, entity_id, snapshot, changed_by_user_id)
VALUES ('INCIDENT', 41, '{"status":"DRAFT"}', :user_id)
RETURNING id AS row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.entity_history WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Изменение записи',
    format($$
        UPDATE public.entity_history
        SET snapshot = '{"status":"READY_FOR_ANALYSIS"}'
        WHERE id = %s
    $$, :row_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Изменения сохранены у исходной записи',
    format($$
        SELECT entity_type, entity_id, snapshot
        FROM public.entity_history
        WHERE id = %s
    $$, :row_id),
    '[
        {
            "entity_type": "INCIDENT",
            "entity_id": 41,
            "snapshot": {
                "status": "READY_FOR_ANALYSIS"
            }
        }
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
