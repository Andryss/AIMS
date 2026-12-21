-- @name INSERT отклоняет серийный номер, отличающийся только регистром
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы equipment_item
-- @feature Учёт оборудования
-- @object public.equipment_item

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_equipment_item() AS row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.equipment_item WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Сработало ограничение уникальности',
    $$
        INSERT INTO public.equipment_item (type, model, serial_number, status)
        VALUES ('NEURALYZER', 'M2', 'db-sn-1', 'AVAILABLE')
    $$,
    '23505'
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Осталась одна запись с этим ключом',
    $$
        SELECT count(*) AS rows FROM public.equipment_item WHERE lower(serial_number) = 'db-sn-1'
    $$,
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
