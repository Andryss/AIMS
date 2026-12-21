-- @name INSERT создаёт заявку без решения и дат содержания под стражей
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы detention_request
-- @feature Задержание
-- @object public.detention_request

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_alien() AS alien_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Добавление записи в detention_request',
    format($$
        INSERT INTO public.detention_request (
            incident_id, subject_name, subject_description, alien_id, duration_days, status,
            created_by_user_id, updated_at
        )
        VALUES (%s, 'Орион', 'Свидетель', %s, 3, 'NEW', %s, now())
    $$, :incident_id, :alien_id, :other_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Поля и значения по умолчанию сохранены',
    $$
        SELECT id > 0 AS generated,
               status,
               duration_days,
               reviewed_by_user_id,
               admitted_at,
               released_at,
               created_at = now() AS stamped
        FROM public.detention_request
        WHERE subject_name = 'Орион'
    $$,
    '[
        {
            "generated": true,
            "status": "NEW",
            "duration_days": 3,
            "reviewed_by_user_id": null,
            "admitted_at": null,
            "released_at": null,
            "stamped": true
        }
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
