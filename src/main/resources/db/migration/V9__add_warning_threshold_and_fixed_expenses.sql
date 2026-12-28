-- Spending warning threshold on users (NONE, PERCENT, AMOUNT)
ALTER TABLE users
    ADD COLUMN spending_warning_mode VARCHAR(16) NOT NULL DEFAULT 'NONE';

ALTER TABLE users
    ADD COLUMN spending_warning_value NUMERIC(19, 4) NULL;

-- Recurring / Fixed monthly spending templates (user-customizable)
CREATE TABLE fixed_expenses (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category_id UUID NOT NULL REFERENCES categories(id),
    payment_method_id UUID NOT NULL REFERENCES payment_methods(id),
    title VARCHAR(160) NOT NULL,
    amount NUMERIC(19, 4) NOT NULL,
    currency CHAR(3) NOT NULL,
    day_of_month SMALLINT NOT NULL DEFAULT 1,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    note VARCHAR(500) NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_fixed_expenses_user ON fixed_expenses(user_id);

-- Tracks which monthly fixed expenses have already been applied for a given YYYY-MM
-- so applying is idempotent and deleting a single month's expense will not respawn it.
CREATE TABLE fixed_expense_applications (
    id UUID PRIMARY KEY,
    fixed_expense_id UUID NOT NULL REFERENCES fixed_expenses(id) ON DELETE CASCADE,
    year_month CHAR(7) NOT NULL,
    expense_id UUID NULL REFERENCES expenses(id) ON DELETE SET NULL,
    applied_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_fixed_expense_application_month UNIQUE (fixed_expense_id, year_month)
);

CREATE INDEX idx_fixed_expense_apps_month ON fixed_expense_applications(year_month);
