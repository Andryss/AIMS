-- @name tender_participant.id имеет свойства BIGSERIAL
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы tender_participant
-- @feature Закупка оборудования
-- @object public.tender_participant

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.serial_id_is('Генерация id и тип BIGSERIAL', 'tender_participant');

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
