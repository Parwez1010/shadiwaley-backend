CREATE TABLE crm_cancellation_review (
    proposal_id uuid NOT NULL REFERENCES proposal(id),
    cancellation_reference varchar(80) NOT NULL,
    reviewed_by uuid NOT NULL REFERENCES employee_account(id),
    reviewed_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    internal_note varchar(500),
    PRIMARY KEY (proposal_id, cancellation_reference)
);

CREATE VIEW crm_current_cancellation AS
SELECT p.id AS proposal_id,
       coalesce(
           CASE WHEN m.relationship_outcome IN ('BROKEN_CANCELLED', 'WITHDRAWN_OR_CLOSED')
                THEN m.outcome_business_id END,
           history.id::text,
           p.id::text
       ) AS cancellation_reference
FROM proposal p
LEFT JOIN relationship_milestone_state m ON m.proposal_id = p.id
LEFT JOIN LATERAL (
    SELECT h.id
    FROM proposal_status_history h
    WHERE h.proposal_id = p.id AND h.status = 'CANCELLED'
    ORDER BY h.created_at DESC, h.id DESC LIMIT 1
) history ON true
WHERE p.status = 'CANCELLED' OR m.relationship_outcome IN ('BROKEN_CANCELLED', 'WITHDRAWN_OR_CLOSED');

CREATE VIEW crm_pending_notification_obligation AS
SELECT obligation.*
FROM crm_notification_obligation obligation
WHERE obligation.category <> 'CLOSURE_REVIEW' OR NOT EXISTS (
    SELECT 1 FROM crm_current_cancellation cancellation
    JOIN crm_cancellation_review review USING (proposal_id, cancellation_reference)
    WHERE cancellation.proposal_id = obligation.proposal_id
);
