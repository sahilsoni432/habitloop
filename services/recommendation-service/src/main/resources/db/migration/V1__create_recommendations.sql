CREATE TABLE recommendations (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    user_id UUID NOT NULL,
    activity_id UUID NOT NULL,
    type VARCHAR(20) NOT NULL CHECK (type IN ('TIMING', 'FREQUENCY')),
    proposed JSONB NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    confidence DOUBLE PRECISION NOT NULL CHECK (confidence >= 0 AND confidence <= 1),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'DISMISSED')),
    created_at TIMESTAMPTZ NOT NULL,
    decided_at TIMESTAMPTZ,
    CONSTRAINT uq_recommendations_tenant_id UNIQUE (tenant_id, id)
);

CREATE INDEX idx_recommendations_tenant_user_created
    ON recommendations (tenant_id, user_id, created_at DESC);
CREATE INDEX idx_recommendations_tenant_user_activity_type
    ON recommendations (tenant_id, user_id, activity_id, type);
CREATE UNIQUE INDEX uq_recommendations_one_pending_per_pair
    ON recommendations (tenant_id, user_id, activity_id, type)
    WHERE status = 'PENDING';
