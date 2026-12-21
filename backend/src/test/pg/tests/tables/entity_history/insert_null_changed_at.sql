-- @name INSERT с NULL в entity_history.changed_at отклоняется
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы entity_history
-- @feature История изменений
-- @object public.entity_history

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset

SELECT count(*) AS count_before FROM public.entity_history \gset

SELECT * FROM test_support.snapshot(
    'Количество записей до действия',
    $$SELECT count(*) AS total FROM public.entity_history$$
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Поле changed_at обязательно',
    format($$
        INSERT INTO public.entity_history (entity_type, entity_id, snapshot, changed_by_user_id, changed_at)
        VALUES ('INCIDENT', 41, '{"status":"DRAFT"}', %s, NULL)
    $$, :user_id),
    '23502'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Число записей не изменилось',
    $$SELECT count(*) AS total FROM public.entity_history$$,
    jsonb_build_array(jsonb_build_object('total', :count_before::bigint))
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
