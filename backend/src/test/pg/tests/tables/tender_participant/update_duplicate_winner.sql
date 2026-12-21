-- @name UPDATE отклоняет второго победителя в одном тендере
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

INSERT INTO public.tender_participant (tender_id, name, proposal, status, created_by_user_id)
VALUES (:tender_id, 'Бета', 'Поставка', 'WINNER', :user_id);

SELECT * FROM test_support.snapshot(
    'Оба предложения до выбора победителя',
    format($$SELECT * FROM public.tender_participant WHERE tender_id = %s ORDER BY id$$, :tender_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Второй победитель в одном тендере запрещён',
    format($$UPDATE public.tender_participant SET status = 'WINNER' WHERE id = %s$$, :row_id),
    '23505'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Исходные статусы первого тендера сохранены',
    format($$SELECT name, status FROM public.tender_participant WHERE tender_id = %s ORDER BY id$$, :tender_id),
    '[{"name": "Альфа", "status": "PARTICIPATING"}, {"name": "Бета", "status": "WINNER"}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
