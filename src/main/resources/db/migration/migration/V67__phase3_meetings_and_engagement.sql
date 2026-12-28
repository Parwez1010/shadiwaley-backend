-- =============================================================================
-- Qabiltu Private Limited — Phase 3: Unified Family Meetings & Engagement Lifecycle
-- Preserves all Phase 1 (V65) & Phase 2 (V66) tables and QBL business IDs.
-- Authoritative relationship milestones hang off the single Proposal anchor.
-- =============================================================================

CREATE SEQUENCE IF NOT EXISTS seq_qbl_mst START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS seq_qbl_mtg START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS seq_qbl_mev START WITH 1 INCREMENT BY 1;

-- -----------------------------------------------------------------------------
-- 1. relationship_milestone_state (1:1 authoritative Phase 3 state per Proposal)
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS relationship_milestone_state (
    id                                  UUID PRIMARY KEY,
    version                             BIGINT NOT NULL DEFAULT 0,
    business_id                         VARCHAR(32) NOT NULL DEFAULT qbl_format_business_id('MST', nextval('seq_qbl_mst')),
    proposal_id                         UUID NOT NULL REFERENCES proposal(id),
    discussion_state                    VARCHAR(40) NOT NULL DEFAULT 'NOT_STARTED',
    discussion_started_at               TIMESTAMPTZ NULL,
    discussion_updated_at               TIMESTAMPTZ NULL,
    meeting_state                       VARCHAR(40) NOT NULL DEFAULT 'NONE',
    active_meeting_id                   UUID NULL,
    engagement_state                    VARCHAR(50) NOT NULL DEFAULT 'NONE',
    engagement_proposed_date            TIMESTAMPTZ NULL,
    engagement_fixed_date               TIMESTAMPTZ NULL,
    engagement_completed_at             TIMESTAMPTZ NULL,
    engagement_timezone                 VARCHAR(64) NOT NULL DEFAULT 'Asia/Kolkata',
    engagement_proposed_by_actor_type   VARCHAR(30) NULL,
    engagement_proposed_by_profile_id   UUID NULL REFERENCES user_profile(id),
    engagement_from_confirmed           BOOLEAN NOT NULL DEFAULT FALSE,
    engagement_from_confirmed_at        TIMESTAMPTZ NULL,
    engagement_from_actor_type          VARCHAR(30) NULL,
    engagement_from_authorization_id    UUID NULL REFERENCES family_consent_authorization(id),
    engagement_to_confirmed             BOOLEAN NOT NULL DEFAULT FALSE,
    engagement_to_confirmed_at          TIMESTAMPTZ NULL,
    engagement_to_actor_type            VARCHAR(30) NULL,
    engagement_to_authorization_id      UUID NULL REFERENCES family_consent_authorization(id),
    engagement_notes                    TEXT NULL,
    engagement_crm_notes                TEXT NULL,
    engagement_cancel_reason            VARCHAR(500) NULL,
    created_at                          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_milestone_state_business_id
    ON relationship_milestone_state(business_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_milestone_state_proposal
    ON relationship_milestone_state(proposal_id);

CREATE INDEX IF NOT EXISTS idx_milestone_state_meeting
    ON relationship_milestone_state(meeting_state);

CREATE INDEX IF NOT EXISTS idx_milestone_state_engagement
    ON relationship_milestone_state(engagement_state, engagement_fixed_date);

-- -----------------------------------------------------------------------------
-- 2. relationship_meeting (multi-round / rescheduled family meetings per Proposal)
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS relationship_meeting (
    id                          UUID PRIMARY KEY,
    version                     BIGINT NOT NULL DEFAULT 0,
    business_id                 VARCHAR(32) NOT NULL DEFAULT qbl_format_business_id('MTG', nextval('seq_qbl_mtg')),
    proposal_id                 UUID NOT NULL REFERENCES proposal(id),
    round_number                INTEGER NOT NULL DEFAULT 1,
    meeting_type                VARCHAR(40) NOT NULL,
    status                      VARCHAR(40) NOT NULL,
    scheduled_at                TIMESTAMPTZ NULL,
    timezone                    VARCHAR(64) NOT NULL DEFAULT 'Asia/Kolkata',
    location_or_instructions    VARCHAR(500) NULL,
    proposed_by_actor_type      VARCHAR(30) NOT NULL,
    proposed_by_user_id         UUID NULL REFERENCES user_account(id),
    proposed_by_employee_id     UUID NULL REFERENCES employee_account(id),
    proposed_by_profile_id      UUID NULL REFERENCES user_profile(id),
    from_confirmed              BOOLEAN NOT NULL DEFAULT FALSE,
    from_confirmed_at           TIMESTAMPTZ NULL,
    from_confirmed_actor_type   VARCHAR(30) NULL,
    from_authorization_id       UUID NULL REFERENCES family_consent_authorization(id),
    to_confirmed                BOOLEAN NOT NULL DEFAULT FALSE,
    to_confirmed_at             TIMESTAMPTZ NULL,
    to_confirmed_actor_type     VARCHAR(30) NULL,
    to_authorization_id         UUID NULL REFERENCES family_consent_authorization(id),
    customer_summary_notes      VARCHAR(1000) NULL,
    crm_coordination_notes      TEXT NULL,
    outcome                     VARCHAR(40) NULL,
    outcome_notes               VARCHAR(1000) NULL,
    rescheduled_from_meeting_id UUID NULL REFERENCES relationship_meeting(id),
    cancel_reason               VARCHAR(500) NULL,
    completed_at                TIMESTAMPTZ NULL,
    cancelled_at                TIMESTAMPTZ NULL,
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_relationship_meeting_business_id
    ON relationship_meeting(business_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_relationship_meeting_proposal_round
    ON relationship_meeting(proposal_id, round_number);

CREATE INDEX IF NOT EXISTS idx_relationship_meeting_proposal_status
    ON relationship_meeting(proposal_id, status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_relationship_meeting_scheduled
    ON relationship_meeting(scheduled_at);

ALTER TABLE relationship_milestone_state
    DROP CONSTRAINT IF EXISTS fk_milestone_state_active_meeting;
ALTER TABLE relationship_milestone_state
    ADD CONSTRAINT fk_milestone_state_active_meeting
    FOREIGN KEY (active_meeting_id) REFERENCES relationship_meeting(id);

-- -----------------------------------------------------------------------------
-- 3. relationship_milestone_event (immutable audit & timeline log)
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS relationship_milestone_event (
    id                          UUID PRIMARY KEY,
    business_id                 VARCHAR(32) NOT NULL DEFAULT qbl_format_business_id('MEV', nextval('seq_qbl_mev')),
    proposal_id                 UUID NOT NULL REFERENCES proposal(id),
    meeting_id                  UUID NULL REFERENCES relationship_meeting(id),
    category                    VARCHAR(30) NOT NULL,
    event_type                  VARCHAR(60) NOT NULL,
    actor_type                  VARCHAR(30) NOT NULL,
    actor_user_id               UUID NULL REFERENCES user_account(id),
    actor_employee_id           UUID NULL REFERENCES employee_account(id),
    actor_profile_id            UUID NULL REFERENCES user_profile(id),
    actor_display_name          VARCHAR(150) NOT NULL,
    previous_state              VARCHAR(60) NULL,
    new_state                   VARCHAR(60) NOT NULL,
    event_date                  TIMESTAMPTZ NULL,
    timezone                    VARCHAR(64) NULL,
    notes                       VARCHAR(1000) NULL,
    internal_crm_notes          TEXT NULL,
    consent_authorization_id    UUID NULL REFERENCES family_consent_authorization(id),
    idempotency_key             VARCHAR(120) NULL,
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_milestone_event_business_id
    ON relationship_milestone_event(business_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_milestone_event_idempotency
    ON relationship_milestone_event(proposal_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_milestone_event_proposal_created
    ON relationship_milestone_event(proposal_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_milestone_event_meeting
    ON relationship_milestone_event(meeting_id);
