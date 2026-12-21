-- @name INSERT создаёт отчёт об устранении последствий без вложений
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы cleanup_report
-- @feature Устранение последствий
-- @object public.cleanup_report

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset
SELECT test_support.create_incident(
    :user_id, status => 'DRAFT', event_type => 'UNIDENTIFIED_SIGHTING'
) AS incident_id \gset
SELECT test_support.create_app_user('db-other') AS other_id \gset

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Добавление записи в cleanup_report',
    format($$
        INSERT INTO public.cleanup_report (incident_id, description, created_by_user_id)
        VALUES (%s, 'Сектор очищен', %s)
    $$, :incident_id, :other_id)
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Поля и значения по умолчанию сохранены',
    format($$
        SELECT id > 0 AS generated,
               incident_id = %s AS linked,
               attachment_file_ids,
               created_at = localtimestamp AS stamped
        FROM public.cleanup_report
        WHERE description = 'Сектор очищен'
    $$, :incident_id),
    '[{"generated": true, "linked": true, "attachment_file_ids": [], "stamped": true}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
