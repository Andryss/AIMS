-- @name INSERT создаёт запись role без описания
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы role
-- @feature Управление доступом
-- @object public.role

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Создание роли',
    $$
        INSERT INTO public.role (name)
        VALUES ('DB_AGENT')
    $$
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Идентификатор сгенерирован, описание отсутствует',
    $$
        SELECT id > 0 AS generated, name, description FROM public.role WHERE name = 'DB_AGENT'
    $$,
    '[{"name": "DB_AGENT", "generated": true, "description": null}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
