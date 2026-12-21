-- @name INSERT записывает снимок сущности, автора и время изменения
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы entity_history
-- @feature История изменений
-- @object public.entity_history

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Добавление записи в entity_history',
    format($$
        INSERT INTO public.entity_history (entity_type, entity_id, snapshot, changed_by_user_id)
        VALUES ('INCIDENT', 41, '{"status":"DRAFT"}', %s)
    $$, :user_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Поля и значения по умолчанию сохранены',
    format($$
        SELECT id > 0 AS generated,
               snapshot,
               changed_by_user_id = %s AS author,
               changed_at = now() AS stamped
        FROM public.entity_history
        WHERE entity_type = 'INCIDENT' AND entity_id = 41
    $$, :user_id),
    '[{"generated": true, "snapshot": {"status": "DRAFT"}, "author": true, "stamped": true}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
