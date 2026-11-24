CREATE TABLE integration_connections (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    user_id UUID NOT NULL,
    provider VARCHAR(20) NOT NULL
        CHECK (provider IN ('DEMO_WEARABLE', 'FITBIT', 'GARMIN', 'PARTNER_APP')),
    activity_id UUID NOT NULL,
    ingest_key_hash BYTEA NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    CONSTRAINT uq_integration_connections_tenant_id UNIQUE (tenant_id, id)
);

CREATE TABLE raw_device_events (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    user_id UUID NOT NULL,
    connection_id UUID NOT NULL,
    source VARCHAR(20) NOT NULL
        CHECK (source IN ('DEMO_WEARABLE', 'FITBIT', 'GARMIN', 'PARTNER_APP')),
    external_event_id VARCHAR(200) NOT NULL,
    event_type VARCHAR(30) NOT NULL
        CHECK (event_type IN ('WORKOUT_COMPLETED', 'STEPS_GOAL_MET', 'SLEEP_GOAL_MET')),
    occurred_at TIMESTAMPTZ NOT NULL,
    value INTEGER NOT NULL,
    payload JSONB NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at TIMESTAMPTZ,
    CONSTRAINT uq_raw_device_events_tenant_source_external
        UNIQUE (tenant_id, source, external_event_id),
    CONSTRAINT ck_raw_device_events_value_range CHECK (
        (event_type = 'WORKOUT_COMPLETED' AND value BETWEEN 1 AND 600)
        OR (event_type = 'STEPS_GOAL_MET' AND value BETWEEN 1 AND 100000)
        OR (event_type = 'SLEEP_GOAL_MET' AND value BETWEEN 60 AND 1080)
    ),
    CONSTRAINT fk_raw_device_events_connection
        FOREIGN KEY (tenant_id, connection_id) REFERENCES integration_connections (tenant_id, id)
);

CREATE INDEX idx_integration_connections_tenant_user
    ON integration_connections (tenant_id, user_id, created_at DESC);
CREATE INDEX idx_raw_device_events_tenant
    ON raw_device_events (tenant_id);
CREATE INDEX idx_raw_device_events_publication
    ON raw_device_events (published_at, received_at);
