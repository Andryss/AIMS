-- @name INSERT с NULL в tender_participant.created_at отклоняется
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы tender_participant
-- @feature Закупка оборудования
-- @object public.tender_participant

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_tender(:user_id) AS tender_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset

SELECT count(*) AS count_before FROM public.tender_participant \gset

SELECT * FROM test_support.snapshot(
    'Количество записей до действия',
    $$SELECT count(*) AS total FROM public.tender_participant$$
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Поле created_at обязательно',
    format($$
        INSERT INTO public.tender_participant (tender_id, name, proposal, status, created_by_user_id, created_at)
        VALUES (%s, 'Альфа', 'Поставка', 'PARTICIPATING', %s, NULL)
    $$, :tender_id, :other_id),
    '23502'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Число записей не изменилось',
    $$SELECT count(*) AS total FROM public.tender_participant$$,
    jsonb_build_array(jsonb_build_object('total', :count_before::bigint))
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
