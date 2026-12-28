-- V63: CRM Match Recommendation and Interaction Event History

CREATE TABLE IF NOT EXISTS crm_match_recommendation (
    id UUID DEFAULT gen_random_uuid() PRIMARY KEY,

    customer_profile_id UUID NOT NULL REFERENCES user_profile(id),
    candidate_profile_id UUID NOT NULL REFERENCES user_profile(id),
    crm_case_id UUID REFERENCES crm_case(id),

    current_status VARCHAR(50) NOT NULL,
    share_count INTEGER NOT NULL DEFAULT 0,

    first_shared_at TIMESTAMPTZ,
    last_shared_at TIMESTAMPTZ,
    last_feedback_at TIMESTAMPTZ,

    last_rejection_reason VARCHAR(100),
    last_rejection_notes TEXT,

    latest_activity_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    assigned_employee_id UUID REFERENCES employee_account(id),

    formal_proposal_id UUID REFERENCES proposal(id),
    formal_rishta_request_id UUID REFERENCES rishta_request(id),

    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_crm_rec_customer_candidate UNIQUE (customer_profile_id, candidate_profile_id)
);

CREATE INDEX IF NOT EXISTS idx_crm_rec_customer_profile ON crm_match_recommendation(customer_profile_id);
CREATE INDEX IF NOT EXISTS idx_crm_rec_candidate_profile ON crm_match_recommendation(candidate_profile_id);
CREATE INDEX IF NOT EXISTS idx_crm_rec_case ON crm_match_recommendation(crm_case_id);
CREATE INDEX IF NOT EXISTS idx_crm_rec_status ON crm_match_recommendation(current_status);
CREATE INDEX IF NOT EXISTS idx_crm_rec_activity ON crm_match_recommendation(latest_activity_at DESC);
CREATE INDEX IF NOT EXISTS idx_crm_rec_assigned_employee ON crm_match_recommendation(assigned_employee_id);

CREATE TABLE IF NOT EXISTS crm_match_recommendation_event (
    id UUID DEFAULT gen_random_uuid() PRIMARY KEY,

    recommendation_id UUID NOT NULL REFERENCES crm_match_recommendation(id) ON DELETE RESTRICT,
    event_type VARCHAR(60) NOT NULL,

    share_attempt_id UUID,
    actor_employee_id UUID REFERENCES employee_account(id),
    actor_name VARCHAR(150),
    event_timestamp TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    previous_status VARCHAR(50),
    new_status VARCHAR(50),

    message_snapshot TEXT,
    feedback_category VARCHAR(50),
    structured_rejection_reason VARCHAR(100),
    internal_notes TEXT,
    metadata_json TEXT,
    idempotency_key VARCHAR(120),

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_crm_rec_event_rec ON crm_match_recommendation_event(recommendation_id, event_timestamp DESC);
CREATE INDEX IF NOT EXISTS idx_crm_rec_event_attempt ON crm_match_recommendation_event(share_attempt_id);
CREATE INDEX IF NOT EXISTS idx_crm_rec_event_actor ON crm_match_recommendation_event(actor_employee_id);
CREATE INDEX IF NOT EXISTS idx_crm_rec_event_type ON crm_match_recommendation_event(event_type);
CREATE UNIQUE INDEX IF NOT EXISTS uq_crm_rec_event_idempotency ON crm_match_recommendation_event(recommendation_id, idempotency_key);

