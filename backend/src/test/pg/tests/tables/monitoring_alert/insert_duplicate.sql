-- @name INSERT отклоняет повторный идентификатор внешнего события
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы monitoring_alert
-- @feature Мониторинг инцидентов
-- @object public.monitoring_alert

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(2);

SELECT test_support.step('Подготовка данных');

SELECT test_support.create_monitoring_alert() AS row_id \gset

SELECT * FROM test_support.snapshot(
    'Исходная запись',
    format($$SELECT * FROM public.monitoring_alert WHERE id = %s$$, :row_id)
);

SELECT test_support.step('Действие');

SELECT * FROM test_support.sqlstate_is(
    'Сработало ограничение уникальности',
    $$
        INSERT INTO public.monitoring_alert (
            external_event_id, source_system, status, event_type, location, detected_at,
            description, raw_payload
        )
        VALUES (
            'db-event', 'Radar', 'NEW', 'UNIDENTIFIED_SIGHTING', 'Сектор 7', localtimestamp,
            'Сигнал', '{"signal":1}'
        )
    $$,
    '23505'
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Осталась одна запись с этим ключом',
    $$
        SELECT count(*) AS rows FROM public.monitoring_alert WHERE external_event_id = 'db-event'
    $$,
    '[{"rows": 1}]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
