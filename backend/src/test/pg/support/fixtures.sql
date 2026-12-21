-- Создаёт пользователя с переданными полями и возвращает его id.
CREATE FUNCTION test_support.create_app_user(
    login text DEFAULT 'db-test-user',
    password_hash text DEFAULT 'original-hash'
) RETURNS bigint
LANGUAGE sql AS $$
    INSERT INTO public.app_user (login, password_hash)
    VALUES (login, password_hash)
    RETURNING id;
$$;

-- Создаёт метаданные файла с переданными полями и возвращает его id.
CREATE FUNCTION test_support.create_stored_file(
    storage_id text DEFAULT 'db-test-storage',
    file_name text DEFAULT 'incident.txt',
    content_type text DEFAULT 'text/plain',
    file_size bigint DEFAULT 1024,
    created_by_user_id bigint DEFAULT NULL,
    created_at timestamptz DEFAULT now()
) RETURNS bigint
LANGUAGE sql AS $$
    INSERT INTO public.stored_file (
        storage_id, file_name, content_type, file_size, created_by_user_id, created_at
    )
    VALUES (storage_id, file_name, content_type, file_size, created_by_user_id, created_at)
    RETURNING id;
$$;

-- Создаёт инцидент с переданными полями и возвращает его id.
CREATE FUNCTION test_support.create_incident(
    created_by_user_id bigint,
    status text DEFAULT 'NEW',
    event_type text DEFAULT 'OBSERVATION',
    location text DEFAULT 'Test location',
    detected_at timestamp DEFAULT LOCALTIMESTAMP,
    description text DEFAULT 'Test incident',
    victim_count integer DEFAULT NULL,
    threat_level integer DEFAULT NULL,
    attachment_file_ids jsonb DEFAULT '[]'::jsonb,
    responsible_user_id bigint DEFAULT NULL,
    executor_user_ids jsonb DEFAULT '[]'::jsonb,
    created_at timestamp DEFAULT LOCALTIMESTAMP,
    updated_at timestamp DEFAULT LOCALTIMESTAMP
) RETURNS bigint
LANGUAGE sql AS $$
    INSERT INTO public.incident (
        status, event_type, location, detected_at, description,
        victim_count, threat_level, attachment_file_ids, created_by_user_id,
        responsible_user_id, executor_user_ids, created_at, updated_at
    )
    VALUES (
        status, event_type, location, detected_at, description,
        victim_count, threat_level, attachment_file_ids, created_by_user_id,
        responsible_user_id, executor_user_ids, created_at, updated_at
    )
    RETURNING id;
$$;

-- Создаёт роль для назначения пользователю или привязки разрешения.
CREATE FUNCTION test_support.create_role(name text DEFAULT 'DB_AGENT') RETURNS bigint
LANGUAGE sql AS $$
    INSERT INTO public.role (name) VALUES (name) RETURNING id;
$$;

-- Создаёт разрешение и возвращает его id.
CREATE FUNCTION test_support.create_permission(code text DEFAULT 'DB_READ') RETURNS bigint
LANGUAGE sql AS $$
    INSERT INTO public.permission (code) VALUES (code) RETURNING id;
$$;

-- Создаёт запись базы знаний для привязки к инциденту или заявке.
CREATE FUNCTION test_support.create_alien(name text DEFAULT 'Орион', classification_key text DEFAULT NULL)
RETURNS bigint LANGUAGE sql AS $$
    INSERT INTO public.alien (name, description, threat_level, classification_key)
    VALUES (name, 'Наблюдение', 1, classification_key)
    RETURNING id;
$$;

-- Создаёт событие мониторинга без привязанного инцидента.
CREATE FUNCTION test_support.create_monitoring_alert(external_event_id text DEFAULT 'db-event')
RETURNS bigint LANGUAGE sql AS $$
    INSERT INTO public.monitoring_alert (
        external_event_id, source_system, status, event_type, location, detected_at, description, raw_payload
    )
    VALUES (external_event_id, 'Radar', 'NEW', 'UNIDENTIFIED_SIGHTING', 'Сектор 7', localtimestamp, 'Сигнал', '{}')
    RETURNING id;
$$;

-- Создаёт заявку на выдачу оборудования для инцидента.
CREATE FUNCTION test_support.create_equipment_movement(
    incident_id bigint, created_by_user_id bigint, quantity integer DEFAULT 1
) RETURNS bigint LANGUAGE sql AS $$
    INSERT INTO public.equipment_movement (
        operation, status, incident_id, equipment_type, quantity, created_by_user_id
    )
    VALUES ('ISSUE', 'PENDING', incident_id, 'NEURALYZER', quantity, created_by_user_id)
    RETURNING id;
$$;

-- Создаёт тендер с необязательной привязкой к заявке на оборудование.
CREATE FUNCTION test_support.create_tender(
    created_by_user_id bigint, incident_id bigint DEFAULT NULL, equipment_movement_id bigint DEFAULT NULL
) RETURNS bigint LANGUAGE sql AS $$
    INSERT INTO public.tender (equipment_type, quantity, incident_id, equipment_movement_id, status, created_by_user_id)
    VALUES ('NEURALYZER', 1, incident_id, equipment_movement_id, 'NEED', created_by_user_id)
    RETURNING id;
$$;

-- Создаёт складской экземпляр оборудования и возвращает его id.
CREATE FUNCTION test_support.create_equipment_item(
    serial_number text DEFAULT 'DB-SN-1', source_tender_id bigint DEFAULT NULL
) RETURNS bigint LANGUAGE sql AS $$
    INSERT INTO public.equipment_item (type, model, serial_number, status, source_tender_id)
    VALUES ('NEURALYZER', 'M1', serial_number, 'AVAILABLE', source_tender_id)
    RETURNING id;
$$;
