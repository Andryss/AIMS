-- @name UPDATE в tender_participant отклоняет ссылку created_by_user_id на отсутствующую запись app_user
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

INSERT INTO public.tender_participant (tender_id, name, proposal, status, created_by_user_id)
VALUES (:tender_id, 'Альфа', 'Поставка', 'PARTICIPATING', :other_id)
RETURNING id AS row_id \gset

SELECT to_jsonb(r) AS row_before FROM public.tender_participant r WHERE id = :row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.tender_participant WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка created_by_user_id на несуществующую запись отклонена',
    format($$
        UPDATE public.tender_participant
        SET created_by_user_id = -1
        WHERE id = %s
    $$, :row_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Все поля и ссылки исходной записи сохранены',
    format($$SELECT * FROM public.tender_participant WHERE id = %s$$, :row_id),
    jsonb_build_array(:'row_before'::jsonb)
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
