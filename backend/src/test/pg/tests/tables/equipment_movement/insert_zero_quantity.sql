-- @name INSERT заявки с нулевым количеством оборудования отклоняется
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_movement
-- @feature Учёт оборудования
-- @object public.equipment_movement

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_equipment_movement(:incident_id, :user_id) AS movement_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.equipment_movement WHERE id = %s$$, :movement_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Нулевое количество при создании запрещено',
    format($$
        INSERT INTO public.equipment_movement (
            operation, status, incident_id, equipment_type, quantity, created_by_user_id
        )
        VALUES ('ISSUE', 'PENDING', %s, 'NEURALYZER', 0, %s)
    $$, :incident_id, :user_id),
    '23514'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Осталась одна заявка на единицу оборудования',
    format($$SELECT quantity FROM public.equipment_movement WHERE incident_id = %s$$, :incident_id),
    '[{"quantity": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
