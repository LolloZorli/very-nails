CREATE TABLE password_reset_tokens (
    token_hash VARCHAR(64) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    expires_at TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL
);

CREATE INDEX ix_password_reset_tokens_user_id ON password_reset_tokens (user_id);
