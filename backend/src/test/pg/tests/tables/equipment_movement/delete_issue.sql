-- @name DELETE выдачи отклоняется, пока на неё ссылается возврат
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_movement
-- @feature Учёт оборудования
-- @object public.equipment_movement

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(3);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_equipment_movement(:incident_id, :user_id) AS movement_id \gset

INSERT INTO public.equipment_movement (
    operation, status, incident_id, equipment_type, quantity, created_by_user_id,
    source_issue_movement_id
)
VALUES ('RETURN', 'PENDING', :incident_id, 'NEURALYZER', 1, :user_id, :movement_id)
RETURNING id AS row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.equipment_movement WHERE incident_id = %s$$, :incident_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Нельзя удалить исходную выдачу',
    format($$DELETE FROM public.equipment_movement WHERE id = %s$$, :movement_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Выдача сохранена',
    format($$
        SELECT count(*) AS rows FROM public.equipment_movement WHERE id = %s AND operation = 'ISSUE'
    $$, :movement_id),
    '[{"rows": 1}]'::jsonb
);

SELECT * FROM test_support.query_is(
    'Возврат ссылается на исходную выдачу',
    format($$
        SELECT count(*) AS rows FROM public.equipment_movement WHERE id = %s AND source_issue_movement_id = %s
    $$, :row_id, :movement_id),
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
