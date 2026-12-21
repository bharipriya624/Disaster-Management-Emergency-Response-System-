-- Disaster Management & Emergency Response System — PostgreSQL Schema Reference
-- Note: Spring Boot (Hibernate ddl-auto=update) also creates/updates these tables automatically.

CREATE TABLE IF NOT EXISTS app_users (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    email VARCHAR(180) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS cyclone_predictions (
    id BIGSERIAL PRIMARY KEY,
    region VARCHAR(180) NOT NULL,
    sea_surface_temp_c DOUBLE PRECISION NOT NULL,
    atmospheric_pressure_hpa DOUBLE PRECISION NOT NULL,
    wind_speed_kmph DOUBLE PRECISION NOT NULL,
    humidity_percent DOUBLE PRECISION NOT NULL,
    forecast_horizon_days INT NOT NULL,
    cyclone_probability_percent INT NOT NULL,
    predicted_severity VARCHAR(60) NOT NULL,
    estimated_landfall_window VARCHAR(120) NOT NULL,
    projected_impact_zones_serialized VARCHAR(1000) NOT NULL,
    risk_summary VARCHAR(2000) NOT NULL,
    recommended_shelter_beds INT NOT NULL,
    recommended_food_packets INT NOT NULL,
    recommended_water_liters INT NOT NULL,
    recommended_medical_kits INT NOT NULL,
    ai_provider_used VARCHAR(60) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by_id BIGINT REFERENCES app_users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS disaster_incidents (
    id BIGSERIAL PRIMARY KEY,
    title VARCHAR(180) NOT NULL,
    disaster_type VARCHAR(30) NOT NULL,
    location VARCHAR(180) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    description VARCHAR(2000) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    reported_by_id BIGINT REFERENCES app_users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS distress_requests (
    id BIGSERIAL PRIMARY KEY,
    disaster_incident_id BIGINT REFERENCES disaster_incidents(id),
    reporter_id BIGINT REFERENCES app_users(id),
    caller_name VARCHAR(120) NOT NULL,
    contact_phone VARCHAR(40),
    location VARCHAR(180) NOT NULL,
    description VARCHAR(1500) NOT NULL,
    urgency VARCHAR(20) NOT NULL,
    flagged_immediate BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS rescue_teams (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(120) NOT NULL UNIQUE,
    specialization VARCHAR(120) NOT NULL,
    base_zone VARCHAR(150) NOT NULL,
    member_count INT NOT NULL,
    lead_user_id BIGINT REFERENCES app_users(id),
    status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS rescue_missions (
    id BIGSERIAL PRIMARY KEY,
    distress_request_id BIGINT NOT NULL REFERENCES distress_requests(id),
    rescue_team_id BIGINT NOT NULL REFERENCES rescue_teams(id),
    priority VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ASSIGNED',
    rescued_count INT NOT NULL DEFAULT 0,
    field_notes VARCHAR(1500),
    dispatched_by_id BIGINT REFERENCES app_users(id),
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS shelters (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(180) NOT NULL,
    location VARCHAR(180) NOT NULL,
    max_capacity INT NOT NULL,
    current_occupancy INT NOT NULL DEFAULT 0,
    contact_person VARCHAR(120) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS evacuees (
    id BIGSERIAL PRIMARY KEY,
    shelter_id BIGINT NOT NULL REFERENCES shelters(id),
    full_name VARCHAR(150) NOT NULL,
    age INT NOT NULL,
    family_group VARCHAR(120),
    medical_need VARCHAR(500),
    urgency VARCHAR(20) NOT NULL,
    treatment_status VARCHAR(20) NOT NULL DEFAULT 'WAITING',
    assigned_medical_note VARCHAR(500),
    checked_in_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS relief_resources (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    category VARCHAR(30) NOT NULL,
    unit VARCHAR(40) NOT NULL,
    warehouse_location VARCHAR(150) NOT NULL,
    initial_stock INT NOT NULL,
    available_stock INT NOT NULL,
    low_stock_alert_sent BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS resource_allocations (
    id BIGSERIAL PRIMARY KEY,
    resource_id BIGINT NOT NULL REFERENCES relief_resources(id),
    shelter_id BIGINT NOT NULL REFERENCES shelters(id),
    quantity INT NOT NULL,
    pre_positioned BOOLEAN NOT NULL DEFAULT FALSE,
    notes VARCHAR(500),
    allocated_by_id BIGINT REFERENCES app_users(id),
    allocated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS notifications (
    id BIGSERIAL PRIMARY KEY,
    type VARCHAR(40) NOT NULL,
    channel VARCHAR(20) NOT NULL,
    target_role VARCHAR(40) NOT NULL,
    title VARCHAR(200) NOT NULL,
    message VARCHAR(2000) NOT NULL,
    whatsapp_url VARCHAR(2000),
    delivered BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS audit_logs (
    id BIGSERIAL PRIMARY KEY,
    actor_email VARCHAR(180) NOT NULL,
    actor_role VARCHAR(40) NOT NULL,
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(80) NOT NULL,
    entity_id BIGINT,
    details VARCHAR(2000) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
