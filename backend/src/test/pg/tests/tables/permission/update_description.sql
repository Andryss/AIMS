-- @name UPDATE меняет описание разрешения, сохраняя code
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы permission
-- @feature Управление доступом
-- @object public.permission

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_permission() AS row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.permission WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Заполнение описания',
    format($$UPDATE public.permission SET description = 'Чтение' WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Описание изменено, ключ сохранён',
    format($$SELECT code, description FROM public.permission WHERE id = %s$$, :row_id),
    '[{"code": "DB_READ", "description": "Чтение"}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
