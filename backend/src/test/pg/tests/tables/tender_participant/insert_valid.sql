-- @name INSERT сохраняет предложение участника тендера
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

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Добавление записи в tender_participant',
    format($$
        INSERT INTO public.tender_participant (tender_id, name, proposal, status, created_by_user_id)
        VALUES (%s, 'Альфа', 'Поставка', 'PARTICIPATING', %s)
    $$, :tender_id, :other_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Поля и значения по умолчанию сохранены',
    format($$
        SELECT id > 0 AS generated,
               status,
               proposal,
               tender_id = %s AS linked,
               created_at = now() AND updated_at = now() AS stamped
        FROM public.tender_participant
        WHERE name = 'Альфа'
    $$, :tender_id),
    '[
        {
            "generated": true,
            "status": "PARTICIPATING",
            "proposal": "Поставка",
            "linked": true,
            "stamped": true
        }
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
