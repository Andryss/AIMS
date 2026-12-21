-- @name detention_request.id имеет свойства BIGSERIAL
-- @parent_suite Тестирование базы данных
-- @suite Тестирование таблицы detention_request
-- @feature Задержание
-- @object public.detention_request

BEGIN;
SET LOCAL search_path = public, test_support;
SELECT plan(1);

-- Проверка схемы

SELECT * FROM test_support.serial_id_is('Генерация id и тип BIGSERIAL', 'detention_request');

-- Завершение и откат тестовых данных
SELECT * FROM finish();
ROLLBACK;
