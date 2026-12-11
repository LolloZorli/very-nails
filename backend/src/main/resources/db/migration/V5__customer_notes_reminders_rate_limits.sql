ALTER TABLE users ADD COLUMN admin_notes TEXT NOT NULL DEFAULT '';
ALTER TABLE bookings ADD COLUMN reminder_claimed_at TIMESTAMP(6) WITHOUT TIME ZONE;
ALTER TABLE bookings ADD COLUMN reminder_sent_at TIMESTAMP(6) WITHOUT TIME ZONE;

CREATE TABLE auth_rate_limits (
    bucket_hash VARCHAR(64) PRIMARY KEY,
    window_started_at TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL,
    attempts INTEGER NOT NULL
);
CREATE INDEX idx_auth_rate_limits_window ON auth_rate_limits(window_started_at);
CREATE INDEX idx_bookings_reminder_due ON bookings(status, start_at) WHERE reminder_sent_at IS NULL;
CREATE INDEX idx_bookings_user_start ON bookings(user_id, start_at DESC);
