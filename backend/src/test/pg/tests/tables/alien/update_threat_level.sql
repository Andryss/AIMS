-- @name UPDATE меняет уровень угрозы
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
    'Изменение поля threat_level',
    format($$
        UPDATE public.alien
        SET threat_level = 3
        WHERE id = %s
    $$, :row_id)
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Изменилось только поле threat_level',
    format($$SELECT * FROM public.alien WHERE id = %s$$, :row_id),
    jsonb_build_array(
        :'row_before'::jsonb || jsonb_build_object('threat_level', 3)
    )
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
