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
    early_warning_triggered BOOLEAN NOT NULL DEFAULT FALSE,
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
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS rescue_teams (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(120) NOT NULL UNIQUE,
    specialization VARCHAR(120) NOT NULL,
    base_zone VARCHAR(150) NOT NULL,
    member_count INT NOT NULL,
    lead_user_id BIGINT REFERENCES app_users(id),
    status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_rescue_teams_member_count CHECK (member_count >= 1)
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
    completed_at TIMESTAMPTZ,
    CONSTRAINT chk_rescue_missions_rescued_count CHECK (rescued_count >= 0)
);

CREATE TABLE IF NOT EXISTS shelters (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(180) NOT NULL,
    location VARCHAR(180) NOT NULL,
    max_capacity INT NOT NULL,
    current_occupancy INT NOT NULL DEFAULT 0,
    contact_person VARCHAR(120) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    near_capacity_alert_sent BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_shelters_max_capacity CHECK (max_capacity >= 1),
    CONSTRAINT chk_shelters_occupancy CHECK (current_occupancy >= 0 AND current_occupancy <= max_capacity),
    CONSTRAINT uk_shelters_name_location UNIQUE (name, location)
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
    checked_out BOOLEAN NOT NULL DEFAULT FALSE,
    checked_in_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_evacuees_age CHECK (age BETWEEN 0 AND 120)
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
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_relief_resources_initial_stock CHECK (initial_stock >= 1),
    CONSTRAINT chk_relief_resources_available_stock CHECK (available_stock >= 0),
    CONSTRAINT uk_relief_resources_name_warehouse UNIQUE (name, warehouse_location)
);

CREATE TABLE IF NOT EXISTS resource_allocations (
    id BIGSERIAL PRIMARY KEY,
    resource_id BIGINT NOT NULL REFERENCES relief_resources(id),
    shelter_id BIGINT NOT NULL REFERENCES shelters(id),
    quantity INT NOT NULL,
    pre_positioned BOOLEAN NOT NULL DEFAULT FALSE,
    notes VARCHAR(500),
    allocated_by_id BIGINT REFERENCES app_users(id),
    allocated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_resource_allocations_quantity CHECK (quantity >= 1)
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

-- Indexes on foreign keys and common query/sort columns
CREATE INDEX IF NOT EXISTS idx_app_users_role ON app_users (role);

CREATE INDEX IF NOT EXISTS idx_cyclone_predictions_created_by_id ON cyclone_predictions (created_by_id);
CREATE INDEX IF NOT EXISTS idx_cyclone_predictions_active_created_at ON cyclone_predictions (active, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_cyclone_predictions_region ON cyclone_predictions (region);
CREATE INDEX IF NOT EXISTS idx_cyclone_predictions_created_at ON cyclone_predictions (created_at DESC);

CREATE INDEX IF NOT EXISTS idx_disaster_incidents_reported_by_id ON disaster_incidents (reported_by_id);
CREATE INDEX IF NOT EXISTS idx_disaster_incidents_status_created_at ON disaster_incidents (status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_disaster_incidents_severity_created_at ON disaster_incidents (severity, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_disaster_incidents_type_status_created_at ON disaster_incidents (disaster_type, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_disaster_incidents_created_at ON disaster_incidents (created_at DESC);

CREATE INDEX IF NOT EXISTS idx_distress_requests_disaster_incident_id ON distress_requests (disaster_incident_id);
CREATE INDEX IF NOT EXISTS idx_distress_requests_reporter_id_created_at ON distress_requests (reporter_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_distress_requests_status_flagged_created_at ON distress_requests (status, flagged_immediate DESC, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_distress_requests_incident_status ON distress_requests (disaster_incident_id, status);

CREATE INDEX IF NOT EXISTS idx_rescue_teams_lead_user_id ON rescue_teams (lead_user_id);
CREATE INDEX IF NOT EXISTS idx_rescue_teams_status_name ON rescue_teams (status, name);

CREATE INDEX IF NOT EXISTS idx_rescue_missions_distress_request_id ON rescue_missions (distress_request_id);
CREATE INDEX IF NOT EXISTS idx_rescue_missions_rescue_team_id_assigned_at ON rescue_missions (rescue_team_id, assigned_at DESC);
CREATE INDEX IF NOT EXISTS idx_rescue_missions_dispatched_by_id ON rescue_missions (dispatched_by_id);
CREATE INDEX IF NOT EXISTS idx_rescue_missions_status_assigned_at ON rescue_missions (status, assigned_at DESC);
CREATE INDEX IF NOT EXISTS idx_rescue_missions_assigned_at ON rescue_missions (assigned_at DESC);

CREATE INDEX IF NOT EXISTS idx_shelters_status_name ON shelters (status, name);
CREATE INDEX IF NOT EXISTS idx_shelters_name ON shelters (name);

CREATE INDEX IF NOT EXISTS idx_evacuees_shelter_id_checked_in_at ON evacuees (shelter_id, checked_in_at DESC);
CREATE INDEX IF NOT EXISTS idx_evacuees_checked_in_at ON evacuees (checked_in_at DESC);
CREATE INDEX IF NOT EXISTS idx_evacuees_urgency ON evacuees (urgency);

CREATE INDEX IF NOT EXISTS idx_relief_resources_category_name ON relief_resources (category, name);
CREATE INDEX IF NOT EXISTS idx_relief_resources_name ON relief_resources (name);

CREATE INDEX IF NOT EXISTS idx_resource_allocations_resource_id ON resource_allocations (resource_id);
CREATE INDEX IF NOT EXISTS idx_resource_allocations_shelter_id_allocated_at ON resource_allocations (shelter_id, allocated_at DESC);
CREATE INDEX IF NOT EXISTS idx_resource_allocations_allocated_by_id ON resource_allocations (allocated_by_id);
CREATE INDEX IF NOT EXISTS idx_resource_allocations_allocated_at ON resource_allocations (allocated_at DESC);

CREATE INDEX IF NOT EXISTS idx_notifications_target_role_created_at ON notifications (target_role, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_type_created_at ON notifications (type, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_created_at ON notifications (created_at DESC);

CREATE INDEX IF NOT EXISTS idx_audit_logs_entity_type_created_at ON audit_logs (entity_type, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_logs_actor_email_created_at ON audit_logs (actor_email, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_logs_created_at ON audit_logs (created_at DESC);
