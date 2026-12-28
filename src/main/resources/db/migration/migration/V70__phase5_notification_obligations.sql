ALTER TABLE crm_follow_up ADD COLUMN recommendation_feedback_id uuid REFERENCES crm_match_recommendation(id);

UPDATE crm_follow_up task SET recommendation_feedback_id = recommendation.id
FROM crm_match_recommendation recommendation
WHERE task.proposal_id IS NULL
  AND recommendation.id::text = substring(task.purpose FROM '^\[REC:([0-9a-f-]{36})\] Follow up on manual WhatsApp recommendation for candidate ');

CREATE INDEX idx_follow_up_feedback_obligation ON crm_follow_up(recommendation_feedback_id, scheduled_at, id)
WHERE recommendation_feedback_id IS NOT NULL AND status IN ('SCHEDULED', 'MISSED');

-- Keep V69 intact. Completed reminders remain queryable as history.
CREATE VIEW crm_operations_work AS
SELECT q.*
FROM crm_operations_queue q
WHERE q.category <> 'CLOSURE_REVIEW' AND
      (q.category <> 'FOLLOW_UP' OR q.follow_up_status = 'COMPLETED' OR NOT EXISTS (
          SELECT 1 FROM crm_follow_up task
          JOIN crm_match_recommendation recommendation ON recommendation.id = task.recommendation_feedback_id
          LEFT JOIN match_interest_pair pair ON pair.pair_key = recommendation.pair_key
          WHERE task.id = q.id
            AND (recommendation.current_status = 'AWAITING_FEEDBACK'
                 OR pair.mutual_state IN ('INTEREST_WITHDRAWN', 'BLOCKED_OR_INELIGIBLE', 'FORMAL_LINKED'))
      ))
  AND q.category <> 'PROFILE_FEEDBACK'
UNION ALL
SELECT q.id, q.business_id, q.category, q.summary, q.stage, q.action, q.priority,
       coalesce(reminder.scheduled_at, q.due_at), q.employee_id, q.alternate_employee_id,
       q.source, q.case_id, q.proposal_id, q.proposal_business_id, q.profile_id, q.follow_up_status
FROM crm_operations_queue q
LEFT JOIN LATERAL (
    SELECT min(task.scheduled_at) AS scheduled_at
    FROM crm_follow_up task
    WHERE task.recommendation_feedback_id = q.id AND task.status IN ('SCHEDULED', 'MISSED')
) reminder ON true
WHERE q.category = 'PROFILE_FEEDBACK'
UNION ALL
SELECT p.id, p.business_id, 'CLOSURE_REVIEW', p.summary,
       CASE WHEN p.outcome IN ('BROKEN_CANCELLED', 'WITHDRAWN_OR_CLOSED')
            THEN 'FORMALLY_CLOSED_REVIEW_REQUIRED' ELSE 'CANCELLED_REVIEW_REQUIRED' END,
       'Review cancellation history', p.priority, NULL,
       p.employee_id, p.alternate_employee_id, p.source_type, p.crm_case_id,
       p.id, p.business_id, p.from_profile_id, NULL
FROM crm_operations_relationship p
WHERE p.status = 'CANCELLED' OR p.outcome IN ('BROKEN_CANCELLED', 'WITHDRAWN_OR_CLOSED');

CREATE TABLE crm_employee_notification (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id uuid NOT NULL REFERENCES employee_account(id),
    obligation_key text NOT NULL,
    category text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    read_at timestamptz,
    UNIQUE (employee_id, obligation_key)
);

CREATE INDEX idx_crm_employee_inbox_page ON crm_employee_notification(employee_id, created_at DESC, id DESC);
CREATE INDEX idx_crm_employee_inbox_unread ON crm_employee_notification(employee_id) WHERE read_at IS NULL;

CREATE VIEW crm_notification_obligation AS
SELECT q.id, q.category, q.proposal_id, q.case_id, q.employee_id, q.alternate_employee_id,
       CASE WHEN q.category = 'FOLLOW_UP' THEN q.due_at END AS visible_after,
       concat(q.category, ':', q.id, ':',
              CASE WHEN q.category IN ('FOLLOW_UP', 'MEETING_CONFIRMATION', 'ENGAGEMENT_CONFIRMATION',
                                       'NIKAH_CONFIRMATION', 'UPCOMING_MEETING', 'UPCOMING_ENGAGEMENT')
                   THEN extract(epoch FROM q.due_at)::text END,
              CASE WHEN q.category IN ('FAMILY_CONSENT', 'MUTUAL_INTEREST_REVIEW') THEN
                   concat(extract(epoch FROM pair.side_a_decided_at), ':', extract(epoch FROM pair.side_b_decided_at))
              END) AS obligation_key
FROM crm_operations_work q
LEFT JOIN match_interest_pair pair ON q.category IN ('FAMILY_CONSENT', 'MUTUAL_INTEREST_REVIEW') AND pair.id = q.id
WHERE q.category IN ('ASSIGNED_LEAD', 'FAMILY_CONSENT', 'MUTUAL_INTEREST_REVIEW', 'INCOMING_RISHTA',
                     'MEETING_CONFIRMATION', 'ENGAGEMENT_CONFIRMATION', 'NIKAH_CONFIRMATION',
                     'NIKAH_VERIFICATION', 'CLOSURE_REVIEW')
   OR (q.category = 'FOLLOW_UP' AND q.follow_up_status IN ('SCHEDULED', 'MISSED'));

-- Each row is an outstanding confirmation for one account and one date/attempt.
CREATE VIEW customer_confirmation_obligation AS
SELECT side.user_id, p.id AS proposal_id, NULL::uuid AS target_profile_id, action.kind,
       concat('confirmation:', action.kind, ':', p.id, ':', action.meeting_id, ':',
              extract(epoch FROM action.proposed_at)) AS delivery_key
FROM crm_operations_relationship p
JOIN relationship_milestone_state m ON m.proposal_id = p.id
LEFT JOIN relationship_meeting meeting ON meeting.id = m.active_meeting_id
CROSS JOIN LATERAL (VALUES (p.from_user_id, true), (p.to_user_id, false)) side(user_id, from_side)
JOIN parent_profile parent ON parent.user_account_id = side.user_id
CROSS JOIN LATERAL (VALUES (CASE WHEN side.from_side THEN p.to_user_id ELSE p.from_user_id END)) partner(user_id)
JOIN parent_profile partner_parent ON partner_parent.user_account_id = partner.user_id
CROSS JOIN LATERAL (VALUES
    ('MEETING', meeting.id, meeting.scheduled_at,
        meeting.status IN ('PROPOSED', 'AWAITING_CONFIRMATION') AND
        NOT CASE WHEN side.from_side THEN meeting.from_confirmed ELSE meeting.to_confirmed END),
    ('ENGAGEMENT', NULL::uuid, m.engagement_proposed_date,
        m.engagement_state IN ('ENGAGEMENT_PROPOSED', 'ENGAGEMENT_CONFIRMATION_PENDING') AND
        NOT CASE WHEN side.from_side THEN m.engagement_from_confirmed ELSE m.engagement_to_confirmed END),
    ('NIKAH', NULL::uuid, m.nikah_proposed_date,
        m.nikah_state IN ('NIKAH_PROPOSED', 'NIKAH_CONFIRMATION_PENDING') AND
        NOT CASE WHEN side.from_side THEN m.nikah_from_confirmed ELSE m.nikah_to_confirmed END)
) action(kind, meeting_id, proposed_at, pending)
WHERE p.status = 'ACCEPTED' AND p.outcome = 'ACTIVE' AND NOT p.blocked
  AND p.mutual_state <> 'INTEREST_WITHDRAWN' AND action.pending AND action.proposed_at IS NOT NULL
  AND nullif(trim(parent.parent_name), '') IS NOT NULL AND nullif(trim(parent.parent_phone), '') IS NOT NULL
  AND upper(coalesce(parent.consent_type, '')) <> 'WITHDRAWN'
  AND upper(coalesce(parent.consent_status, '')) <> 'WITHDRAWN'
  AND upper(coalesce(partner_parent.consent_type, '')) <> 'WITHDRAWN'
  AND upper(coalesce(partner_parent.consent_status, '')) <> 'WITHDRAWN'
UNION ALL
SELECT viewer.user_account_id, NULL, other.id, 'WALI',
       concat('confirmation:WALI:', pair.id, ':', extract(epoch FROM side.decided_at))
FROM match_interest_pair pair
CROSS JOIN LATERAL (VALUES
    (pair.profile_a_id, pair.profile_b_id, pair.side_a_authorization_id, pair.side_a_decided_at),
    (pair.profile_b_id, pair.profile_a_id, pair.side_b_authorization_id, pair.side_b_decided_at)
) side(profile_id, other_id, authorization_id, decided_at)
JOIN user_profile viewer ON viewer.id = side.profile_id
JOIN user_profile other ON other.id = side.other_id
JOIN parent_profile parent ON parent.user_account_id = viewer.user_account_id
LEFT JOIN LATERAL (
    SELECT a.status FROM family_consent_authorization a
    WHERE a.pair_key = pair.pair_key AND a.authorizing_profile_id = viewer.id
      AND a.status IN ('ACTIVE', 'WITHDRAWN')
    ORDER BY a.authorized_at DESC, a.id DESC LIMIT 1
) latest_consent ON true
WHERE pair.mutual_state = 'AUTHORIZATION_PENDING' AND latest_consent.status IS NULL
  AND nullif(trim(parent.parent_name), '') IS NOT NULL AND nullif(trim(parent.parent_phone), '') IS NOT NULL
  AND upper(coalesce(parent.consent_type, '')) <> 'WITHDRAWN'
  AND upper(coalesce(parent.consent_status, '')) <> 'WITHDRAWN'
  AND NOT EXISTS (
      SELECT 1 FROM family_consent_authorization a
      WHERE a.authorizing_profile_id = viewer.id AND a.authorized_action = 'STANDING_WALI_CONSENT' AND a.status = 'ACTIVE'
  )
  AND NOT EXISTS (
      SELECT 1 FROM user_block b WHERE (b.blocker_user_id, b.blocked_user_id) IN
          ((viewer.user_account_id, other.user_account_id), (other.user_account_id, viewer.user_account_id))
  );

CREATE VIEW crm_interest_attribution AS
SELECT pair.id, pair.profile_a_id, pair.profile_b_id, pair.mutual_state, pair.created_at,
       CASE
           WHEN crm.evidence AND self_service.evidence THEN 'MIXED'
           WHEN crm.evidence THEN 'CRM_ASSISTED'
           WHEN self_service.evidence THEN 'SELF_SERVICE'
           ELSE 'UNKNOWN'
       END AS channel
FROM match_interest_pair pair
CROSS JOIN LATERAL (SELECT pair.rec_a_to_b_id IS NOT NULL OR pair.rec_b_to_a_id IS NOT NULL
    OR coalesce('EMPLOYEE' IN (pair.side_a_actor_type, pair.side_b_actor_type), false) AS evidence) crm
CROSS JOIN LATERAL (SELECT pair.formal_rishta_request_id IS NOT NULL
    OR coalesce(pair.side_a_actor_type IN ('CUSTOMER', 'GUARDIAN')
             OR pair.side_b_actor_type IN ('CUSTOMER', 'GUARDIAN'), false) AS evidence) self_service;
