-- @name DELETE из app_user отклоняется при наличии ссылки из entity_history
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы entity_history
-- @feature История изменений
-- @object public.entity_history

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(3);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset

INSERT INTO public.entity_history (entity_type, entity_id, snapshot, changed_by_user_id)
VALUES ('INCIDENT', 41, '{"status":"DRAFT"}', :user_id)
RETURNING id AS row_id \gset

SELECT to_jsonb(r) AS row_before FROM public.entity_history r WHERE id = :row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.entity_history WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Нельзя удалить автора записи',
    format($$DELETE FROM public.app_user WHERE id = %s$$, :user_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'После отказа все поля и ссылки исходной записи сохранены',
    format($$SELECT * FROM public.entity_history WHERE id = %s$$, :row_id),
    jsonb_build_array(:'row_before'::jsonb)
);

SELECT * FROM test_support.query_is(
    'Запись в app_user сохранена',
    format($$SELECT count(*) AS rows FROM public.app_user WHERE id = %s$$, :user_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
