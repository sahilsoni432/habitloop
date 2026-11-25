ALTER TABLE activity_logs
    ADD COLUMN occurred_at TIMESTAMPTZ;

UPDATE activity_logs
SET occurred_at = created_at;

ALTER TABLE activity_logs
    ALTER COLUMN occurred_at SET NOT NULL;

ALTER TABLE activity_logs
    ADD COLUMN timezone VARCHAR(100);

UPDATE activity_logs AS logs
SET timezone = activities.timezone
FROM activities
WHERE activities.id = logs.activity_id;

ALTER TABLE activity_logs
    ALTER COLUMN timezone SET NOT NULL;
