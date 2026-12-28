-- =============================================================================
-- Migration: V65__phase1_unified_rishta_lifecycle.sql
-- Description: Phase 1 Unified Rishta Lifecycle foundation:
--   1. Optimistic locking (@Version) on proposal, crm_case, rishta_request
--   2. Explicit Proposal <-> RishtaRequest link column & unique partial index
--   3. Cross-channel actor attribution on proposal & proposal_status_history
--   4. Unordered active proposal uniqueness protection & pipeline query indexes
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. Proposal columns: optimistic locking, rishta link, actor attribution & lifecycle timestamps
-- -----------------------------------------------------------------------------
ALTER TABLE proposal ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE proposal ADD COLUMN IF NOT EXISTS rishta_request_id UUID NULL REFERENCES rishta_request(id);
ALTER TABLE proposal ADD COLUMN IF NOT EXISTS last_updated_by_actor_type VARCHAR(30);
ALTER TABLE proposal ADD COLUMN IF NOT EXISTS last_updated_by_user_id UUID NULL REFERENCES user_account(id);
ALTER TABLE proposal ADD COLUMN IF NOT EXISTS viewed_at TIMESTAMPTZ NULL;
ALTER TABLE proposal ADD COLUMN IF NOT EXISTS last_status_at TIMESTAMPTZ NULL;
ALTER TABLE proposal ADD COLUMN IF NOT EXISTS closed_reason TEXT NULL;

UPDATE proposal
SET last_status_at = COALESCE(last_updated_at, updated_at, dispatched_at, created_at)
WHERE last_status_at IS NULL;

UPDATE proposal
SET last_updated_by_actor_type = 'EMPLOYEE'
WHERE last_updated_by_actor_type IS NULL
  AND last_updated_by_employee_id IS NOT NULL;

-- -----------------------------------------------------------------------------
-- 2. Proposal Status History columns: non-employee actor attribution
-- -----------------------------------------------------------------------------
ALTER TABLE proposal_status_history ADD COLUMN IF NOT EXISTS actor_type VARCHAR(30);
ALTER TABLE proposal_status_history ADD COLUMN IF NOT EXISTS actor_user_id UUID NULL REFERENCES user_account(id);

UPDATE proposal_status_history
SET actor_type = 'EMPLOYEE'
WHERE actor_type IS NULL
  AND actor_employee_id IS NOT NULL;

-- -----------------------------------------------------------------------------
-- 3. Optimistic locking columns on crm_case & rishta_request
-- -----------------------------------------------------------------------------
ALTER TABLE crm_case ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE rishta_request ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

-- -----------------------------------------------------------------------------
-- 4. Indexes for cross-channel lookup & database-level pipeline filtering
-- -----------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_proposal_rishta_request_id
    ON proposal(rishta_request_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_proposal_rishta_request_id
    ON proposal(rishta_request_id)
    WHERE rishta_request_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_proposal_pair_unordered
    ON proposal (LEAST(from_profile_id, to_profile_id), GREATEST(from_profile_id, to_profile_id));

CREATE INDEX IF NOT EXISTS idx_family_subscription_user_current
    ON family_subscription(user_account_id, current_subscription, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_crm_follow_up_proposal_scheduled
    ON crm_follow_up(proposal_id, scheduled_at DESC);

-- Guarded unique partial index on active unordered pair so clean environments enforce
-- invariant in PostgreSQL while dirty historical datasets are surfaced via read-only reconciliation.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM proposal
        WHERE status IN ('SENT', 'VIEWED', 'INTERESTED', 'SHORTLISTED', 'MEETING_DISCUSSION', 'ACCEPTED')
        GROUP BY LEAST(from_profile_id, to_profile_id), GREATEST(from_profile_id, to_profile_id)
        HAVING COUNT(*) > 1
    ) THEN
        EXECUTE '
            CREATE UNIQUE INDEX IF NOT EXISTS uq_proposal_active_unordered_pair
            ON proposal (LEAST(from_profile_id, to_profile_id), GREATEST(from_profile_id, to_profile_id))
            WHERE status IN (''SENT'', ''VIEWED'', ''INTERESTED'', ''SHORTLISTED'', ''MEETING_DISCUSSION'', ''ACCEPTED'')
        ';
    END IF;
END $$;
