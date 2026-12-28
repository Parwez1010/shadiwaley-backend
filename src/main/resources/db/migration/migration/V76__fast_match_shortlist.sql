CREATE TABLE IF NOT EXISTS crm_match_shortlist (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    version bigint NOT NULL DEFAULT 0,
    customer_profile_id uuid NOT NULL REFERENCES user_profile(id),
    candidate_profile_id uuid NOT NULL REFERENCES user_profile(id),
    pair_key varchar(80) NOT NULL,
    crm_case_id uuid REFERENCES crm_case(id),
    added_by_employee_id uuid REFERENCES employee_account(id),
    added_by_name varchar(150),
    status varchar(20) NOT NULL DEFAULT 'SHORTLISTED' CHECK (status IN ('SHORTLISTED', 'REMOVED')),
    match_score integer,
    why_this_match varchar(500),
    note varchar(500),
    recommendation_id uuid REFERENCES crm_match_recommendation(id),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    removed_at timestamptz,
    CONSTRAINT uq_crm_match_shortlist_pair UNIQUE (customer_profile_id, candidate_profile_id)
);

CREATE INDEX IF NOT EXISTS idx_crm_match_shortlist_cust_status
    ON crm_match_shortlist (customer_profile_id, status, updated_at DESC);

CREATE INDEX IF NOT EXISTS idx_crm_match_shortlist_emp_status
    ON crm_match_shortlist (added_by_employee_id, status, updated_at DESC);

CREATE INDEX IF NOT EXISTS idx_user_profile_fast_match
    ON user_profile (profile_status, candidate_age)
    WHERE profile_status IN ('LIVE', 'VERIFIED');

CREATE INDEX IF NOT EXISTS idx_parent_profile_fast_match
    ON parent_profile (lower(district), lower(maslak));
