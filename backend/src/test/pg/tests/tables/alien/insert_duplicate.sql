-- @name INSERT отклоняет повторный ключ классификации
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы alien
-- @feature База знаний об инопланетянах
-- @object public.alien

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_alien(classification_key => 'orion') AS row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.alien WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Сработало ограничение уникальности',
    $$
        INSERT INTO public.alien (name, description, threat_level, classification_key)
        VALUES ('Другой', 'Осмотр', 2, 'orion')
    $$,
    '23505'
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Осталась одна запись с этим ключом',
    $$SELECT count(*) AS rows FROM public.alien WHERE classification_key = 'orion'$$,
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
