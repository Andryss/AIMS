-- @name INSERT создаёт заявку на выдачу без получателя и даты завершения
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_movement
-- @feature Учёт оборудования
-- @object public.equipment_movement

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Добавление записи в equipment_movement',
    format($$
        INSERT INTO public.equipment_movement (
            operation, status, incident_id, equipment_type, quantity, created_by_user_id
        )
        VALUES ('ISSUE', 'PENDING', %s, 'NEURALYZER', 1, %s)
    $$, :incident_id, :other_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Поля и значения по умолчанию сохранены',
    $$
        SELECT id > 0 AS generated,
               operation,
               quantity,
               status,
               responsible_user_id,
               completed_at,
               created_at = now() AS stamped
        FROM public.equipment_movement
        WHERE equipment_type = 'NEURALYZER'
    $$,
    '[
        {
            "generated": true,
            "operation": "ISSUE",
            "quantity": 1,
            "status": "PENDING",
            "responsible_user_id": null,
            "completed_at": null,
            "stamped": true
        }
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
