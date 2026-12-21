-- @name UPDATE меняет описание роли, сохраняя name
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы role
-- @feature Управление доступом
-- @object public.role

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_role() AS row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.role WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Заполнение описания',
    format($$UPDATE public.role SET description = 'Чтение' WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Описание изменено, ключ сохранён',
    format($$SELECT name, description FROM public.role WHERE id = %s$$, :row_id),
    '[{"name": "DB_AGENT", "description": "Чтение"}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
