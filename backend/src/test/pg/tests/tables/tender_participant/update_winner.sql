-- @name UPDATE позволяет выбрать победителя другого тендера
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
SELECT test_support.create_tender(:user_id) AS second_id \gset

INSERT INTO public.tender_participant (tender_id, name, proposal, status, created_by_user_id)
VALUES (:tender_id, 'Бета', 'Поставка', 'WINNER', :user_id),
       (:second_id, 'Гамма', 'Поставка', 'PARTICIPATING', :user_id);

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.tender_participant WHERE tender_id IN (%s, %s)$$, :tender_id, :second_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Выбор победителя во втором тендере',
    format($$UPDATE public.tender_participant SET status = 'WINNER' WHERE tender_id = %s$$, :second_id)
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Победитель первого тендера сохранён',
    format($$SELECT name, status FROM public.tender_participant WHERE tender_id = %s$$, :tender_id),
    '[{"name":"Бета","status":"WINNER"}]'::jsonb
);

SELECT * FROM test_support.query_is(
    'У второго тендера свой победитель',
    format($$
        SELECT count(*) AS rows FROM public.tender_participant WHERE tender_id = %s AND status = 'WINNER'
    $$, :second_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
