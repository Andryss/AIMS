-- @name INSERT со ссылкой на отсутствующего пользователя отклоняется
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы stored_file
-- @feature Работа с файлами
-- @object public.stored_file

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT
    count(*) AS count_before
FROM
    public.stored_file \gset

SELECT * FROM test_support.snapshot(
    'Количество записей до действия',
    'SELECT count(*) AS total FROM public.stored_file'
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Получен SQLSTATE FOREIGN KEY',
    $$
        INSERT INTO public.stored_file(storage_id, file_name, content_type, file_size, created_by_user_id)
            VALUES ('db-test-storage', 'incident.txt', 'text/plain', 1024, -9223372036854775808)
    $$,
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Число файлов сохранилось',
    $$
        SELECT
            count(*) AS total
        FROM
            public.stored_file
    $$,
    jsonb_build_array(jsonb_build_object('total', :count_before::bigint))
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
