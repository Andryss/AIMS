-- @name UPDATE выбирает победителя тендера
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы tender_participant
-- @feature Закупка оборудования
-- @object public.tender_participant

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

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

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Изменение записи',
    format($$
        UPDATE public.tender_participant
        SET status = 'WINNER'
        WHERE id = %s
    $$, :row_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Изменения сохранены у исходной записи',
    format($$
        SELECT status, tender_id = %s AS linked
        FROM public.tender_participant
        WHERE id = %s
    $$, :tender_id, :row_id),
    '[{"status": "WINNER", "linked": true}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
