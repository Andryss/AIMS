-- @name INSERT создаёт запись permission без описания
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы permission
-- @feature Управление доступом
-- @object public.permission

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Создание разрешения',
    $$
        INSERT INTO public.permission (code)
        VALUES ('DB_READ')
    $$
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Идентификатор сгенерирован, описание отсутствует',
    $$
        SELECT id > 0 AS generated, code, description FROM public.permission WHERE code = 'DB_READ'
    $$,
    '[{"code": "DB_READ", "generated": true, "description": null}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
