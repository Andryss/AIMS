-- @name INSERT привязывает закупку к инциденту и заявке на оборудование
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы tender
-- @feature Закупка оборудования
-- @object public.tender

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_equipment_movement(:incident_id, :user_id) AS movement_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Добавление записи в tender',
    format($$
        INSERT INTO public.tender (
            equipment_type, quantity, incident_id, equipment_movement_id, status,
            created_by_user_id
        )
        VALUES ('NEURALYZER', 2, %s, %s, 'NEED', %s)
    $$, :incident_id, :movement_id, :other_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Поля и значения по умолчанию сохранены',
    format($$
        SELECT id > 0 AS generated,
               status,
               conditions,
               incident_id = %s AS linked,
               equipment_movement_id = %s AS requested,
               created_at = now() AND updated_at = now() AS stamped
        FROM public.tender
        WHERE quantity = 2
    $$, :incident_id, :movement_id),
    '[
        {
            "generated": true,
            "status": "NEED",
            "conditions": null,
            "linked": true,
            "requested": true,
            "stamped": true
        }
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
