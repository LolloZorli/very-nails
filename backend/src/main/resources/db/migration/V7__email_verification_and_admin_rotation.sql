ALTER TABLE users ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE users ADD COLUMN admin_password_version VARCHAR(128) NOT NULL DEFAULT '';

-- Revoke the older long-lived bearer tokens once so the 12-hour lifetime takes effect immediately.
UPDATE users SET auth_version = auth_version + 1;

CREATE TABLE email_verification_tokens (
    token_hash VARCHAR(64) PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL
);
CREATE INDEX idx_email_verification_expiry ON email_verification_tokens(expires_at);
