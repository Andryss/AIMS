-- @name DELETE тендера сохраняет заявку, инцидент и автора
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы tender
-- @feature Закупка оборудования
-- @object public.tender

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(4);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_equipment_movement(:incident_id, :user_id) AS movement_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset

INSERT INTO public.tender (
    equipment_type, quantity, incident_id, equipment_movement_id, status, created_by_user_id
)
VALUES ('NEURALYZER', 2, :incident_id, :movement_id, 'NEED', :other_id)
RETURNING id AS row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.tender WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Удаление зависимой записи',
    format($$DELETE FROM public.tender WHERE id = %s$$, :row_id)
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Запись удалена',
    format($$SELECT * FROM public.tender WHERE id = %s$$, :row_id),
    '[]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Запись в equipment_movement сохранена',
    format($$SELECT count(*) AS rows FROM public.equipment_movement WHERE id = %s$$, :movement_id),
    '[{"rows": 1}]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Запись в app_user сохранена',
    format($$SELECT count(*) AS rows FROM public.app_user WHERE id = %s$$, :other_id),
    '[{"rows": 1}]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Инцидент сохранён',
    format($$SELECT count(*) AS rows FROM public.incident WHERE id = %s$$, :incident_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
