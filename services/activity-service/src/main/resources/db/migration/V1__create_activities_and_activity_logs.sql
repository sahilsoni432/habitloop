CREATE TABLE activities (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    user_id UUID NOT NULL,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(1000),
    frequency VARCHAR(10) NOT NULL CHECK (frequency IN ('DAILY', 'WEEKLY', 'CUSTOM')),
    days_of_week VARCHAR(20) NOT NULL,
    preferred_time TIME NOT NULL,
    timezone VARCHAR(100) NOT NULL,
    status VARCHAR(10) NOT NULL CHECK (status IN ('ACTIVE', 'COMPLETED')),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    deleted_at TIMESTAMPTZ,
    CONSTRAINT ck_activities_days_of_week CHECK (
        days_of_week = '' OR days_of_week ~ '^[1-7](,[1-7])*$'
    )
);

CREATE TABLE activity_logs (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    activity_id UUID NOT NULL REFERENCES activities (id),
    user_id UUID NOT NULL,
    status VARCHAR(10) NOT NULL CHECK (status IN ('DONE', 'MISSED')),
    logged_for DATE NOT NULL,
    source VARCHAR(10) NOT NULL CHECK (source IN ('UI', 'DEVICE')),
    idempotency_key VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    CONSTRAINT uq_activity_logs_tenant_idempotency UNIQUE (tenant_id, idempotency_key)
);

CREATE INDEX idx_activities_tenant_id ON activities (tenant_id);
CREATE INDEX idx_activities_user_id ON activities (user_id);
CREATE INDEX idx_activity_logs_tenant_id ON activity_logs (tenant_id);
CREATE INDEX idx_activity_logs_user_id ON activity_logs (user_id);
CREATE INDEX idx_activity_logs_activity_id ON activity_logs (activity_id);
CREATE INDEX idx_activity_logs_published_created ON activity_logs (published_at, created_at);
