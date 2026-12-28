-- =============================================================================
-- Qabiltu Private Limited — Phase 4: Unified Nikah, Marriage Outcome & Closure
-- Extends relationship_milestone_state & relationship_milestone_event safely.
-- Preserves all Phase 1 (V65), Phase 2 (V66) & Phase 3 (V67) data cleanly.
-- =============================================================================

CREATE SEQUENCE IF NOT EXISTS seq_qbl_cls START WITH 1 INCREMENT BY 1;

-- -----------------------------------------------------------------------------
-- 1. Extend relationship_milestone_state with Nikah & Final Outcome columns
-- -----------------------------------------------------------------------------
ALTER TABLE relationship_milestone_state
    ADD COLUMN IF NOT EXISTS nikah_state                        VARCHAR(50) NOT NULL DEFAULT 'NONE',
    ADD COLUMN IF NOT EXISTS nikah_proposed_date                TIMESTAMPTZ NULL,
    ADD COLUMN IF NOT EXISTS nikah_fixed_date                   TIMESTAMPTZ NULL,
    ADD COLUMN IF NOT EXISTS nikah_timezone                     VARCHAR(64) NOT NULL DEFAULT 'Asia/Kolkata',
    ADD COLUMN IF NOT EXISTS nikah_venue_or_instructions        VARCHAR(500) NULL,
    ADD COLUMN IF NOT EXISTS nikah_proposed_by_actor_type       VARCHAR(30) NULL,
    ADD COLUMN IF NOT EXISTS nikah_proposed_by_profile_id       UUID NULL REFERENCES user_profile(id),
    ADD COLUMN IF NOT EXISTS nikah_from_confirmed               BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS nikah_from_confirmed_at            TIMESTAMPTZ NULL,
    ADD COLUMN IF NOT EXISTS nikah_from_actor_type              VARCHAR(30) NULL,
    ADD COLUMN IF NOT EXISTS nikah_from_authorization_id        UUID NULL REFERENCES family_consent_authorization(id),
    ADD COLUMN IF NOT EXISTS nikah_to_confirmed                 BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS nikah_to_confirmed_at              TIMESTAMPTZ NULL,
    ADD COLUMN IF NOT EXISTS nikah_to_actor_type                VARCHAR(30) NULL,
    ADD COLUMN IF NOT EXISTS nikah_to_authorization_id          UUID NULL REFERENCES family_consent_authorization(id),
    ADD COLUMN IF NOT EXISTS nikah_notes                        TEXT NULL,
    ADD COLUMN IF NOT EXISTS nikah_crm_notes                    TEXT NULL,
    ADD COLUMN IF NOT EXISTS nikah_cancel_reason                VARCHAR(500) NULL,

    ADD COLUMN IF NOT EXISTS nikah_completion_reported_at       TIMESTAMPTZ NULL,
    ADD COLUMN IF NOT EXISTS nikah_ceremony_completed_at        TIMESTAMPTZ NULL,
    ADD COLUMN IF NOT EXISTS nikah_completion_reported_by_side  VARCHAR(30) NULL,
    ADD COLUMN IF NOT EXISTS nikah_completion_reported_by_actor VARCHAR(30) NULL,
    ADD COLUMN IF NOT EXISTS nikah_completion_from_confirmed    BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS nikah_completion_to_confirmed      BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS nikah_completion_report_source     VARCHAR(60) NULL,
    ADD COLUMN IF NOT EXISTS nikah_completion_report_ref        VARCHAR(255) NULL,

    ADD COLUMN IF NOT EXISTS nikah_verification_status          VARCHAR(40) NOT NULL DEFAULT 'NOT_REPORTED',
    ADD COLUMN IF NOT EXISTS nikah_verified_at                  TIMESTAMPTZ NULL,
    ADD COLUMN IF NOT EXISTS nikah_verified_by_employee_id      UUID NULL REFERENCES employee_account(id),
    ADD COLUMN IF NOT EXISTS nikah_verification_method          VARCHAR(60) NULL,
    ADD COLUMN IF NOT EXISTS nikah_verification_reference       VARCHAR(255) NULL,
    ADD COLUMN IF NOT EXISTS nikah_verification_notes           TEXT NULL,

    ADD COLUMN IF NOT EXISTS relationship_outcome               VARCHAR(40) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN IF NOT EXISTS outcome_business_id                VARCHAR(32) NULL,
    ADD COLUMN IF NOT EXISTS outcome_reason                     VARCHAR(500) NULL,
    ADD COLUMN IF NOT EXISTS outcome_crm_notes                  TEXT NULL,
    ADD COLUMN IF NOT EXISTS outcome_closed_at                  TIMESTAMPTZ NULL,
    ADD COLUMN IF NOT EXISTS outcome_closed_by_actor_type       VARCHAR(30) NULL,
    ADD COLUMN IF NOT EXISTS outcome_closed_by_employee_id      UUID NULL REFERENCES employee_account(id),
    ADD COLUMN IF NOT EXISTS outcome_closed_by_user_id          UUID NULL REFERENCES user_account(id),
    ADD COLUMN IF NOT EXISTS crm_case_closed_on_outcome         BOOLEAN NOT NULL DEFAULT FALSE;

CREATE UNIQUE INDEX IF NOT EXISTS uq_milestone_state_outcome_business_id
    ON relationship_milestone_state(outcome_business_id)
    WHERE outcome_business_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_milestone_state_nikah
    ON relationship_milestone_state(nikah_state, nikah_verification_status);

CREATE INDEX IF NOT EXISTS idx_milestone_state_outcome
    ON relationship_milestone_state(relationship_outcome, outcome_closed_at DESC);
