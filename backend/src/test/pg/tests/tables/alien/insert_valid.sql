-- @name INSERT добавляет объект базы знаний с пустым списком фотографий
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы alien
-- @feature База знаний об инопланетянах
-- @object public.alien

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Добавление записи в alien',
    $$
        INSERT INTO public.alien (name, description, threat_level, classification_key)
        VALUES ('Орион', 'Наблюдение', 1, 'orion')
    $$
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Поля и значения по умолчанию сохранены',
    $$
        SELECT id > 0 AS generated,
               name,
               threat_level,
               photo_file_ids,
               created_at = localtimestamp AS stamped
        FROM public.alien
        WHERE classification_key = 'orion'
    $$,
    '[
        {
            "generated": true,
            "name": "Орион",
            "threat_level": 1,
            "photo_file_ids": [],
            "stamped": true
        }
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
