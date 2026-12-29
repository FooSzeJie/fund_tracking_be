-- Extra / irregular income records (part-time, freelance, bonus, etc.)
CREATE TABLE incomes (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(160) NOT NULL,
    source VARCHAR(60) NULL,
    amount NUMERIC(19, 4) NOT NULL,
    currency CHAR(3) NOT NULL,
    exchange_rate NUMERIC(19, 8) NOT NULL DEFAULT 1.0,
    base_amount NUMERIC(19, 4) NOT NULL,
    income_date DATE NOT NULL,
    note VARCHAR(500) NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_incomes_user_date ON incomes(user_id, income_date DESC);
