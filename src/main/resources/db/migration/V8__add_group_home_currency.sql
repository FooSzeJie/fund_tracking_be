-- Optional per-group home/comparison currency (falls back to user base_currency when NULL)
ALTER TABLE finance_groups
    ADD COLUMN home_currency CHAR(3) NULL;
