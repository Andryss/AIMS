-- @name UPDATE в incident отклоняет ссылку monitoring_alert_id на отсутствующую запись monitoring_alert
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы incident
-- @feature Управление инцидентами
-- @object public.incident

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

-- Подготовка данных
SELECT test_support.step('Подготовка данных');

SELECT test_support.create_app_user() AS user_id \gset

INSERT INTO public.incident (
    status, event_type, location, detected_at, description, created_by_user_id
)
VALUES ('DRAFT', 'UNIDENTIFIED_SIGHTING', 'Сектор 7', localtimestamp, 'Сигнал', :user_id)
RETURNING id AS row_id \gset

SELECT to_jsonb(r) AS row_before FROM public.incident r WHERE id = :row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.incident WHERE id = %s$$, :row_id)
);

-- Действие
SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Ссылка monitoring_alert_id на несуществующую запись отклонена',
    format($$
        UPDATE public.incident
        SET monitoring_alert_id = -1
        WHERE id = %s
    $$, :row_id),
    '23503'
);

-- Проверка результата
SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Все поля и ссылки исходной записи сохранены',
    format($$SELECT * FROM public.incident WHERE id = %s$$, :row_id),
    jsonb_build_array(:'row_before'::jsonb)
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
