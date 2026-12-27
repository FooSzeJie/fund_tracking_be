-- Add platform role (USER vs SUPERADMIN) and account active status for Superadmin Dashboard management
ALTER TABLE users ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT 'USER' CHECK (role IN ('USER', 'SUPERADMIN'));
ALTER TABLE users ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE;

CREATE INDEX idx_users_role_active ON users (role, is_active);
