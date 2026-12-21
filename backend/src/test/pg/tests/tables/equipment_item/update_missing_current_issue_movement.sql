-- @name UPDATE в equipment_item отклоняет ссылку current_issue_movement_id на отсутствующую запись equipment_movement
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_item
-- @feature Учёт оборудования
-- @object public.equipment_item

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_tender(:user_id) AS tender_id \gset

INSERT INTO public.equipment_item (type, model, serial_number, status, source_tender_id)
VALUES ('NEURALYZER', 'M1', 'DB-SN-1', 'AVAILABLE', :tender_id)
RETURNING id AS row_id \gset

SELECT to_jsonb(r) AS row_before FROM public.equipment_item r WHERE id = :row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.equipment_item WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка current_issue_movement_id на несуществующую запись отклонена',
    format($$
        UPDATE public.equipment_item
        SET current_issue_movement_id = -1
        WHERE id = %s
    $$, :row_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Все поля и ссылки исходной записи сохранены',
    format($$SELECT * FROM public.equipment_item WHERE id = %s$$, :row_id),
    jsonb_build_array(:'row_before'::jsonb)
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
