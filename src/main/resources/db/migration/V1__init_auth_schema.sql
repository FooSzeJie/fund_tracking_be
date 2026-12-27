-- Phase 1 Auth & User Preferences schema
-- Matches docs/specs/database-schema.md sections 2.1 and 2.2

CREATE TABLE users (
    id                      UUID                        DEFAULT gen_random_uuid() PRIMARY KEY,
    email                   VARCHAR(255)                NOT NULL UNIQUE,
    password_hash           VARCHAR(255)                NOT NULL,
    display_name            VARCHAR(100)                NOT NULL,
    base_currency           CHAR(3)                     DEFAULT 'MYR' NOT NULL,
    default_monthly_revenue NUMERIC(19, 4)              DEFAULT 0 NOT NULL CHECK (default_monthly_revenue >= 0),
    theme_mode              VARCHAR(10)                 DEFAULT 'SYSTEM' NOT NULL CHECK (theme_mode IN ('LIGHT', 'DARK', 'SYSTEM')),
    language                VARCHAR(10)                 DEFAULT 'en' NOT NULL CHECK (language IN ('en', 'zh')),
    created_at              TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL,
    updated_at              TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL
);

CREATE TABLE refresh_tokens (
    id                      UUID                        DEFAULT gen_random_uuid() PRIMARY KEY,
    user_id                 UUID                        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash              VARCHAR(255)                NOT NULL UNIQUE,
    expires_at              TIMESTAMP WITH TIME ZONE    NOT NULL,
    revoked_at              TIMESTAMP WITH TIME ZONE    NULL,
    created_at              TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL
);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);
