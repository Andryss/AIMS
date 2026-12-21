-- @name DELETE предложения сохраняет тендер и автора
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы tender_participant
-- @feature Закупка оборудования
-- @object public.tender_participant

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(3);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_tender(:user_id) AS tender_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset

INSERT INTO public.tender_participant (tender_id, name, proposal, status, created_by_user_id)
VALUES (:tender_id, 'Альфа', 'Поставка', 'PARTICIPATING', :other_id)
RETURNING id AS row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.tender_participant WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Удаление зависимой записи',
    format($$DELETE FROM public.tender_participant WHERE id = %s$$, :row_id)
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Запись удалена',
    format($$SELECT * FROM public.tender_participant WHERE id = %s$$, :row_id),
    '[]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Запись в tender сохранена',
    format($$SELECT count(*) AS rows FROM public.tender WHERE id = %s$$, :tender_id),
    '[{"rows": 1}]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Запись в app_user сохранена',
    format($$SELECT count(*) AS rows FROM public.app_user WHERE id = %s$$, :other_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
