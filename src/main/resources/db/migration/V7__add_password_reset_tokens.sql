-- Password reset verification codes (6-digit OTP stored as salted SHA-256 hex digest)
CREATE TABLE password_reset_tokens (
    id          UUID                        DEFAULT gen_random_uuid() PRIMARY KEY,
    user_id     UUID                        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    code_hash   VARCHAR(64)                 NOT NULL,
    expires_at  TIMESTAMP WITH TIME ZONE    NOT NULL,
    used_at     TIMESTAMP WITH TIME ZONE    NULL,
    attempts    INTEGER                     NOT NULL DEFAULT 0,
    created_at  TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL
);

CREATE INDEX idx_password_reset_tokens_user_created
    ON password_reset_tokens (user_id, created_at DESC);
