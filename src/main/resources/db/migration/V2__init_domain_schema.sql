-- Phase 1 & 2 Domain Schema: Monthly Revenues, Categories, Payment Methods,
-- Finance Groups, Group Members, Expenses, and Exchange Rates.
-- Matches docs/specs/database-schema.md and docs/specs/erd.md.

CREATE TABLE monthly_revenues (
    id                      UUID                        DEFAULT gen_random_uuid() PRIMARY KEY,
    user_id                 UUID                        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    year_month              CHAR(7)                     NOT NULL,
    amount                  NUMERIC(19, 4)              NOT NULL CHECK (amount >= 0),
    currency                CHAR(3)                     NOT NULL,
    note                    VARCHAR(255)                NULL,
    created_at              TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL,
    updated_at              TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL,
    CONSTRAINT uq_monthly_revenues_user_month UNIQUE (user_id, year_month)
);

CREATE TABLE categories (
    id                      UUID                        DEFAULT gen_random_uuid() PRIMARY KEY,
    user_id                 UUID                        NULL REFERENCES users(id) ON DELETE CASCADE,
    name                    VARCHAR(80)                 NOT NULL,
    icon                    VARCHAR(50)                 NULL,
    color                   VARCHAR(20)                 NULL,
    is_system               BOOLEAN                     DEFAULT FALSE NOT NULL,
    is_archived             BOOLEAN                     DEFAULT FALSE NOT NULL,
    created_at              TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL
);

CREATE INDEX idx_categories_user_id ON categories (user_id);

CREATE TABLE payment_methods (
    id                      UUID                        DEFAULT gen_random_uuid() PRIMARY KEY,
    user_id                 UUID                        NULL REFERENCES users(id) ON DELETE CASCADE,
    name                    VARCHAR(80)                 NOT NULL,
    icon                    VARCHAR(50)                 NULL,
    is_system               BOOLEAN                     DEFAULT FALSE NOT NULL,
    is_archived             BOOLEAN                     DEFAULT FALSE NOT NULL,
    created_at              TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL
);

CREATE INDEX idx_payment_methods_user_id ON payment_methods (user_id);

CREATE TABLE finance_groups (
    id                      UUID                        DEFAULT gen_random_uuid() PRIMARY KEY,
    owner_id                UUID                        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name                    VARCHAR(120)                NOT NULL,
    description             VARCHAR(500)                NULL,
    mode                    VARCHAR(20)                 DEFAULT 'PERSONAL' NOT NULL CHECK (mode IN ('PERSONAL', 'SHARED')),
    invite_code             VARCHAR(16)                 NULL UNIQUE,
    currency                CHAR(3)                     NOT NULL,
    budget_amount           NUMERIC(19, 4)              NOT NULL CHECK (budget_amount >= 0),
    start_date              DATE                        NULL,
    end_date                DATE                        NULL,
    is_archived             BOOLEAN                     DEFAULT FALSE NOT NULL,
    created_at              TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL,
    updated_at              TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL
);

CREATE INDEX idx_finance_groups_owner_id ON finance_groups (owner_id);

CREATE TABLE group_members (
    id                      UUID                        DEFAULT gen_random_uuid() PRIMARY KEY,
    group_id                UUID                        NOT NULL REFERENCES finance_groups(id) ON DELETE CASCADE,
    user_id                 UUID                        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role                    VARCHAR(20)                 DEFAULT 'MEMBER' NOT NULL CHECK (role IN ('OWNER', 'MEMBER')),
    joined_at               TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL,
    CONSTRAINT uq_group_members_group_user UNIQUE (group_id, user_id)
);

CREATE INDEX idx_group_members_user_id ON group_members (user_id);

CREATE TABLE expenses (
    id                      UUID                        DEFAULT gen_random_uuid() PRIMARY KEY,
    user_id                 UUID                        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    usage_mode              VARCHAR(20)                 DEFAULT 'DAILY' NOT NULL CHECK (usage_mode IN ('DAILY', 'GROUP')),
    group_id                UUID                        NULL REFERENCES finance_groups(id) ON DELETE CASCADE,
    category_id             UUID                        NOT NULL REFERENCES categories(id) ON DELETE RESTRICT,
    payment_method_id       UUID                        NOT NULL REFERENCES payment_methods(id) ON DELETE RESTRICT,
    amount                  NUMERIC(19, 4)              NOT NULL CHECK (amount > 0),
    currency                CHAR(3)                     NOT NULL,
    exchange_rate           NUMERIC(19, 8)              DEFAULT 1 NOT NULL CHECK (exchange_rate > 0),
    base_amount             NUMERIC(19, 4)              NOT NULL CHECK (base_amount >= 0),
    group_amount            NUMERIC(19, 4)              NULL CHECK (group_amount IS NULL OR group_amount >= 0),
    expense_date            DATE                        NOT NULL,
    note                    VARCHAR(500)                NULL,
    created_at              TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL,
    updated_at              TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL,
    CONSTRAINT chk_expenses_usage_mode_group CHECK (
        (usage_mode = 'DAILY' AND group_id IS NULL)
        OR (usage_mode = 'GROUP' AND group_id IS NOT NULL)
    )
);

CREATE INDEX idx_expenses_daily_user_date ON expenses (user_id, usage_mode, expense_date DESC);
CREATE INDEX idx_expenses_daily_user_cat_date ON expenses (user_id, usage_mode, category_id, expense_date DESC);
CREATE INDEX idx_expenses_group_date ON expenses (group_id, usage_mode, expense_date DESC);

CREATE TABLE exchange_rates (
    id                      UUID                        DEFAULT gen_random_uuid() PRIMARY KEY,
    from_currency           CHAR(3)                     NOT NULL,
    to_currency             CHAR(3)                     NOT NULL,
    rate                    NUMERIC(19, 8)              NOT NULL CHECK (rate > 0),
    updated_at              TIMESTAMP WITH TIME ZONE    DEFAULT NOW() NOT NULL,
    CONSTRAINT uq_exchange_rates_pair UNIQUE (from_currency, to_currency)
);

-- Seed system default spending categories (read-only)
INSERT INTO categories (user_id, name, icon, color, is_system, is_archived) VALUES
    (NULL, 'Food & Beverage', 'restaurant',         '#F97316', TRUE, FALSE),
    (NULL, 'Item',            'shopping_bag',       '#EC4899', TRUE, FALSE),
    (NULL, 'Game',            'sports_esports',     '#8B5CF6', TRUE, FALSE),
    (NULL, 'Network Fee',     'wifi',               '#06B6D4', TRUE, FALSE),
    (NULL, 'Transport',       'directions_transit', '#3B82F6', TRUE, FALSE),
    (NULL, 'Bills',           'receipt_long',       '#EAB308', TRUE, FALSE),
    (NULL, 'Other',           'category',           '#6B7280', TRUE, FALSE);

-- Seed system default payment methods (selection-only tags; no balances, no transfers)
INSERT INTO payment_methods (user_id, name, icon, is_system, is_archived) VALUES
    (NULL, 'Cash',        'payments',        TRUE, FALSE),
    (NULL, 'TNG',         'qr_code_scanner', TRUE, FALSE),
    (NULL, 'Debit Card',  'credit_card',     TRUE, FALSE),
    (NULL, 'Credit Card', 'credit_score',    TRUE, FALSE),
    (NULL, 'Other',       'more_horiz',      TRUE, FALSE);

-- Seed baseline travel reference exchange rates to MYR (users can override per expense)
INSERT INTO exchange_rates (from_currency, to_currency, rate) VALUES
    ('USD', 'MYR', 4.45000000),
    ('SGD', 'MYR', 3.30000000),
    ('JPY', 'MYR', 0.02950000),
    ('EUR', 'MYR', 4.82000000),
    ('GBP', 'MYR', 5.65000000),
    ('THB', 'MYR', 0.13000000);
