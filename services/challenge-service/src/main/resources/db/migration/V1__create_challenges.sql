CREATE TABLE challenges (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    owner_id UUID NOT NULL,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(1000),
    visibility VARCHAR(10) NOT NULL CHECK (visibility IN ('PUBLIC', 'PRIVATE')),
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_challenges_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT ck_challenges_date_range CHECK (end_date >= start_date)
);

CREATE TABLE challenge_participants (
    tenant_id UUID NOT NULL,
    challenge_id UUID NOT NULL,
    user_id UUID NOT NULL,
    activity_id UUID NOT NULL,
    joined_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    left_at TIMESTAMPTZ,
    left_published_at TIMESTAMPTZ,
    PRIMARY KEY (challenge_id, user_id),
    CONSTRAINT fk_challenge_participants_challenge
        FOREIGN KEY (tenant_id, challenge_id) REFERENCES challenges (tenant_id, id)
);

CREATE TABLE challenge_invites (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    challenge_id UUID NOT NULL,
    code VARCHAR(64) NOT NULL UNIQUE,
    created_by UUID NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_challenge_invites_challenge
        FOREIGN KEY (tenant_id, challenge_id) REFERENCES challenges (tenant_id, id)
);

CREATE INDEX idx_challenges_tenant_created ON challenges (tenant_id, created_at DESC);
CREATE INDEX idx_challenge_participants_tenant_user ON challenge_participants (tenant_id, user_id);
CREATE INDEX idx_challenge_participants_publication ON challenge_participants (published_at, joined_at);
CREATE INDEX idx_challenge_participants_left_publication
    ON challenge_participants (left_published_at, left_at);
CREATE INDEX idx_challenge_invites_tenant_code ON challenge_invites (tenant_id, code);
