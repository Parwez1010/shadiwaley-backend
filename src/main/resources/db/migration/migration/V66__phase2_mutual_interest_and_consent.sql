-- =============================================================================
-- Migration: V66__phase2_mutual_interest_and_consent.sql
-- Description: Phase 2 Verified Mutual Interest, Family Consent & Wali Authorization
--   1. ParentProfile consent metadata columns (verification/evidence status)
--   2. family_consent_authorization ledger table (QBL-CNS-XXXXXX)
--   3. match_interest_pair canonical unordered pair table (QBL-MNT-XXXXXX)
--   4. crm_match_recommendation.pair_key backfill & index
--   5. Safe non-destructive baseline alignment without rewriting Phase 1 rows
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. ParentProfile explicit consent status & evidence metadata columns
-- -----------------------------------------------------------------------------
ALTER TABLE parent_profile ADD COLUMN IF NOT EXISTS consent_status VARCHAR(30) DEFAULT 'UNVERIFIED';
ALTER TABLE parent_profile ADD COLUMN IF NOT EXISTS consent_evidence_type VARCHAR(40) NULL;
ALTER TABLE parent_profile ADD COLUMN IF NOT EXISTS consent_evidence_reference VARCHAR(255) NULL;
ALTER TABLE parent_profile ADD COLUMN IF NOT EXISTS consent_recorded_by_actor_type VARCHAR(30) NULL;
ALTER TABLE parent_profile ADD COLUMN IF NOT EXISTS consent_recorded_by_user_id UUID NULL REFERENCES user_account(id);
ALTER TABLE parent_profile ADD COLUMN IF NOT EXISTS consent_recorded_by_employee_id UUID NULL REFERENCES employee_account(id);

UPDATE parent_profile
SET consent_status = CASE
    WHEN UPPER(COALESCE(consent_type, '')) = 'WITHDRAWN' THEN 'WITHDRAWN'
    ELSE 'UNVERIFIED'
END
WHERE consent_status IS NULL;

-- -----------------------------------------------------------------------------
-- 2. Family & Wali Authorization Ledger (QBL-CNS-XXXXXX)
-- -----------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS seq_qbl_cns START WITH 1 INCREMENT BY 1;

CREATE TABLE IF NOT EXISTS family_consent_authorization (
    id                              UUID PRIMARY KEY,
    version                         BIGINT NOT NULL DEFAULT 0,
    business_id                     VARCHAR(32) NOT NULL DEFAULT qbl_format_business_id('CNS', nextval('seq_qbl_cns')),
    authorizing_profile_id          UUID NOT NULL REFERENCES user_profile(id),
    authorizing_user_id             UUID NOT NULL REFERENCES user_account(id),
    counterparty_profile_id         UUID NULL REFERENCES user_profile(id),
    pair_key                        VARCHAR(80) NULL,
    match_interest_pair_id          UUID NULL,
    recommendation_id               UUID NULL REFERENCES crm_match_recommendation(id),
    proposal_id                     UUID NULL REFERENCES proposal(id),
    rishta_request_id               UUID NULL REFERENCES rishta_request(id),
    actor_type                      VARCHAR(30) NOT NULL,
    actor_user_id                   UUID NULL REFERENCES user_account(id),
    actor_employee_id               UUID NULL REFERENCES employee_account(id),
    actor_display_name              VARCHAR(150) NOT NULL,
    guardian_name                   VARCHAR(150) NULL,
    guardian_relation               VARCHAR(40) NULL,
    authorized_action               VARCHAR(50) NOT NULL,
    verification_mode               VARCHAR(40) NOT NULL,
    evidence_source                 VARCHAR(40) NOT NULL,
    evidence_reference              VARCHAR(255) NOT NULL,
    consent_scope                   VARCHAR(80) NOT NULL,
    status                          VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    authorized_at                   TIMESTAMPTZ NOT NULL,
    withdrawn_at                    TIMESTAMPTZ NULL,
    withdrawn_reason                VARCHAR(500) NULL,
    withdrawn_by_actor_type         VARCHAR(30) NULL,
    withdrawn_by_user_id            UUID NULL REFERENCES user_account(id),
    withdrawn_by_employee_id        UUID NULL REFERENCES employee_account(id),
    superseded_by_id                UUID NULL REFERENCES family_consent_authorization(id),
    idempotency_key                 VARCHAR(120) NULL,
    created_at                      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_family_consent_business_id
    ON family_consent_authorization(business_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_family_consent_idempotency
    ON family_consent_authorization(authorizing_profile_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_family_consent_profile_status
    ON family_consent_authorization(authorizing_profile_id, status, authorized_at DESC);

CREATE INDEX IF NOT EXISTS idx_family_consent_pair
    ON family_consent_authorization(pair_key, authorizing_profile_id, status);

CREATE INDEX IF NOT EXISTS idx_family_consent_rec
    ON family_consent_authorization(recommendation_id);

CREATE INDEX IF NOT EXISTS idx_family_consent_proposal
    ON family_consent_authorization(proposal_id);

-- -----------------------------------------------------------------------------
-- 3. Canonical Pair Mutual Interest Engine (QBL-MNT-XXXXXX)
-- -----------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS seq_qbl_mnt START WITH 1 INCREMENT BY 1;

CREATE TABLE IF NOT EXISTS match_interest_pair (
    id                              UUID PRIMARY KEY,
    version                         BIGINT NOT NULL DEFAULT 0,
    business_id                     VARCHAR(32) NOT NULL DEFAULT qbl_format_business_id('MNT', nextval('seq_qbl_mnt')),
    pair_key                        VARCHAR(80) NOT NULL,
    profile_a_id                    UUID NOT NULL REFERENCES user_profile(id),
    profile_b_id                    UUID NOT NULL REFERENCES user_profile(id),
    side_a_decision                 VARCHAR(30) NOT NULL DEFAULT 'NO_RESPONSE',
    side_a_decided_at               TIMESTAMPTZ NULL,
    side_a_actor_type               VARCHAR(30) NULL,
    side_a_authorization_id         UUID NULL REFERENCES family_consent_authorization(id),
    side_b_decision                 VARCHAR(30) NOT NULL DEFAULT 'NO_RESPONSE',
    side_b_decided_at               TIMESTAMPTZ NULL,
    side_b_actor_type               VARCHAR(30) NULL,
    side_b_authorization_id         UUID NULL REFERENCES family_consent_authorization(id),
    rec_a_to_b_id                   UUID NULL REFERENCES crm_match_recommendation(id),
    rec_b_to_a_id                   UUID NULL REFERENCES crm_match_recommendation(id),
    formal_proposal_id              UUID NULL REFERENCES proposal(id),
    formal_rishta_request_id        UUID NULL REFERENCES rishta_request(id),
    mutual_state                    VARCHAR(50) NOT NULL DEFAULT 'NO_INTEREST',
    last_state_reason               VARCHAR(255) NULL,
    last_evaluated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at                      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_match_interest_pair_distinct CHECK (profile_a_id <> profile_b_id),
    CONSTRAINT ck_match_interest_pair_order CHECK (profile_a_id::text COLLATE "C" < profile_b_id::text COLLATE "C")
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_match_interest_pair_business_id
    ON match_interest_pair(business_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_match_interest_pair_key
    ON match_interest_pair(pair_key);

CREATE INDEX IF NOT EXISTS idx_match_interest_pair_a
    ON match_interest_pair(profile_a_id, mutual_state);

CREATE INDEX IF NOT EXISTS idx_match_interest_pair_b
    ON match_interest_pair(profile_b_id, mutual_state);

CREATE INDEX IF NOT EXISTS idx_match_interest_pair_proposal
    ON match_interest_pair(formal_proposal_id);

CREATE INDEX IF NOT EXISTS idx_match_interest_pair_rishta
    ON match_interest_pair(formal_rishta_request_id);

ALTER TABLE family_consent_authorization
    DROP CONSTRAINT IF EXISTS fk_family_consent_match_pair;
ALTER TABLE family_consent_authorization
    ADD CONSTRAINT fk_family_consent_match_pair
    FOREIGN KEY (match_interest_pair_id) REFERENCES match_interest_pair(id);

-- -----------------------------------------------------------------------------
-- 4. Recommendation pair_key support for O(1) reciprocal lookups
-- -----------------------------------------------------------------------------
ALTER TABLE crm_match_recommendation ADD COLUMN IF NOT EXISTS pair_key VARCHAR(80) NULL;

UPDATE crm_match_recommendation
SET pair_key = LEAST(customer_profile_id::text, candidate_profile_id::text) || ':' ||
               GREATEST(customer_profile_id::text, candidate_profile_id::text)
WHERE pair_key IS NULL;

ALTER TABLE crm_match_recommendation ALTER COLUMN pair_key SET NOT NULL;

CREATE INDEX IF NOT EXISTS idx_crm_rec_pair_key
    ON crm_match_recommendation(pair_key, current_status);
