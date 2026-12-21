-- @name UPDATE обновляет фотографии объекта базы знаний
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы alien
-- @feature База знаний об инопланетянах
-- @object public.alien

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

INSERT INTO public.alien (name, description, threat_level, classification_key)
VALUES ('Орион', 'Наблюдение', 1, 'orion')
RETURNING id AS row_id \gset

SELECT to_jsonb(r) AS row_before FROM public.alien r WHERE id = :row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.alien WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Изменение поля photo_file_ids',
    format($$
        UPDATE public.alien
        SET photo_file_ids = '[21]'::jsonb
        WHERE id = %s
    $$, :row_id)
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Изменилось только поле photo_file_ids',
    format($$SELECT * FROM public.alien WHERE id = %s$$, :row_id),
    jsonb_build_array(
        :'row_before'::jsonb || jsonb_build_object('photo_file_ids', '[21]'::jsonb)
    )
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
