ALTER TABLE employee_account
    ADD COLUMN IF NOT EXISTS assigned_languages varchar(255);

CREATE INDEX IF NOT EXISTS idx_employee_crm_auto_assign
    ON employee_account (role, status, account_status)
    WHERE deleted_at IS NULL;
