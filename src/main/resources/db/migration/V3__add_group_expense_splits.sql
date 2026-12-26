-- Phase 3 Shared Group Expense Splits
-- Matches docs/specs/database-schema.md section 3.4

CREATE TABLE group_expense_splits (
    id                      UUID                        DEFAULT gen_random_uuid() PRIMARY KEY,
    expense_id              UUID                        NOT NULL REFERENCES expenses(id) ON DELETE CASCADE,
    user_id                 UUID                        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    share_amount            NUMERIC(19, 4)              NOT NULL CHECK (share_amount >= 0),
    is_settled              BOOLEAN                     DEFAULT FALSE NOT NULL,
    settled_at              TIMESTAMP WITH TIME ZONE    NULL,
    CONSTRAINT uq_group_splits_expense_user UNIQUE (expense_id, user_id)
);

CREATE INDEX idx_group_expense_splits_expense_id ON group_expense_splits (expense_id);
CREATE INDEX idx_group_expense_splits_user_id ON group_expense_splits (user_id);
