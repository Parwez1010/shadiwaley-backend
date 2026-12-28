ALTER TABLE autopilot_dispatch_item
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS responded_by_employee_id UUID REFERENCES employee_account(id),
    ADD COLUMN IF NOT EXISTS responded_by_name VARCHAR(150),
    ADD COLUMN IF NOT EXISTS consent_authorization_id UUID REFERENCES family_consent_authorization(id);

CREATE INDEX IF NOT EXISTS idx_autopilot_dispatch_item_responded_at
    ON autopilot_dispatch_item (dispatch_batch_id, response_status, responded_at DESC);
