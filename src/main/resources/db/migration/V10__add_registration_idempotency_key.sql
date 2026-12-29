-- Idempotency key for safe registration retries on slow/unstable mobile networks & Cloud Run cold starts
ALTER TABLE users
    ADD COLUMN registration_request_id VARCHAR(64) NULL;

CREATE UNIQUE INDEX uq_users_registration_request_id
    ON users (registration_request_id);
