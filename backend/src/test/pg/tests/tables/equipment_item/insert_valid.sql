-- @name INSERT добавляет оборудование из тендера на склад без получателя
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_item
-- @feature Учёт оборудования
-- @object public.equipment_item

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_tender(:user_id) AS tender_id \gset

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Добавление записи в equipment_item',
    format($$
        INSERT INTO public.equipment_item (type, model, serial_number, status, source_tender_id)
        VALUES ('NEURALYZER', 'M1', 'DB-SN-1', 'AVAILABLE', %s)
    $$, :tender_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Поля и значения по умолчанию сохранены',
    format($$
        SELECT id > 0 AS generated,
               status,
               holder_user_id,
               current_issue_movement_id,
               source_tender_id = %s AS purchased,
               created_at = now() AS stamped
        FROM public.equipment_item
        WHERE serial_number = 'DB-SN-1'
    $$, :tender_id),
    '[
        {
            "generated": true,
            "status": "AVAILABLE",
            "holder_user_id": null,
            "current_issue_movement_id": null,
            "purchased": true,
            "stamped": true
        }
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
