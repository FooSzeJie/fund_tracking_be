-- Add optional dedicated title/name column to expenses (separate from note)
ALTER TABLE expenses
    ADD COLUMN title VARCHAR(120) NULL;
