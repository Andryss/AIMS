-- @name INSERT сохраняет данные внешнего события до регистрации инцидента
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы monitoring_alert
-- @feature Мониторинг инцидентов
-- @object public.monitoring_alert

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

SELECT test_support.step('Действие');

SELECT * FROM test_support.run_sql(
    'Добавление записи в monitoring_alert',
    $$
        INSERT INTO public.monitoring_alert (
            external_event_id, source_system, status, event_type, location, detected_at,
            description, raw_payload
        )
        VALUES (
            'db-event', 'Radar', 'NEW', 'UNIDENTIFIED_SIGHTING', 'Сектор 7', localtimestamp,
            'Сигнал', '{"signal":1}'
        )
    $$
);

SELECT test_support.step('Проверка результата');

SELECT * FROM test_support.query_is(
    'Поля и значения по умолчанию сохранены',
    $$
        SELECT id > 0 AS generated,
               status,
               media_urls,
               raw_payload,
               incident_id,
               created_at = localtimestamp AND received_at = localtimestamp AS stamped
        FROM public.monitoring_alert
        WHERE external_event_id = 'db-event'
    $$,
    '[
        {
            "generated": true,
            "status": "NEW",
            "media_urls": [],
            "raw_payload": {
                "signal": 1
            },
            "incident_id": null,
            "stamped": true
        }
    ]'::jsonb
);

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
