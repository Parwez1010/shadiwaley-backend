ALTER TABLE rishta_request
    ADD COLUMN IF NOT EXISTS paused boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS paused_at timestamptz,
    ADD COLUMN IF NOT EXISTS paused_reason varchar(500),
    ADD COLUMN IF NOT EXISTS paused_by_proposal_id uuid REFERENCES proposal(id);

CREATE INDEX IF NOT EXISTS idx_rishta_request_paused
    ON rishta_request (paused) WHERE paused = true;

-- Task 3B hardening: move paused PENDING rishta requests (without a Proposal) out of INCOMING_RISHTA
-- into PAUSED_REVIEW so CRM sees them explicitly without customer leaks or actionable pending noise.
CREATE OR REPLACE VIEW crm_operations_queue AS
SELECT f.id, f.business_id, 'FOLLOW_UP'::text AS category, up.candidate_first_name AS summary,
       c.stage, f.purpose AS action, c.priority, f.scheduled_at AS due_at,
       c.assigned_employee_id AS employee_id, NULL::uuid AS alternate_employee_id,
       coalesce(p.source_type, c.source, 'CRM_CASE') AS source, c.id AS case_id,
       p.id AS proposal_id, p.business_id AS proposal_business_id, up.id AS profile_id,
       f.status AS follow_up_status
FROM crm_follow_up f
JOIN crm_case c ON c.id = f.crm_case_id
JOIN user_profile up ON up.id = c.user_profile_id
LEFT JOIN crm_operations_relationship p ON p.id = f.proposal_id
WHERE f.status = 'COMPLETED' OR (f.status IN ('SCHEDULED', 'MISSED')
      AND c.status IN ('OPEN', 'IN_PROGRESS', 'WAITING_FOR_FAMILY', 'WAITING_FOR_INTERNAL_REVIEW')
      AND (p.id IS NULL OR (p.lifecycle_phase IN ('ACTIVE', 'CONFIRMED') AND NOT p.paused
           AND NOT p.blocked AND p.mutual_state <> 'INTEREST_WITHDRAWN')))
UNION ALL
SELECT r.id, r.business_id, 'PROFILE_FEEDBACK', concat_ws(' / ', f.candidate_first_name, t.candidate_first_name),
       r.current_status, 'Record sharing feedback', coalesce(c.priority, 'MEDIUM'),
       coalesce(task.scheduled_at, r.last_shared_at + interval '48 hours'),
       CASE WHEN r.crm_case_id IS NULL THEN r.assigned_employee_id ELSE c.assigned_employee_id END,
       NULL, 'CRM_ASSISTED', r.crm_case_id, NULL, NULL, f.id, NULL
FROM crm_match_recommendation r
JOIN user_profile f ON f.id = r.customer_profile_id
JOIN user_profile t ON t.id = r.candidate_profile_id
LEFT JOIN crm_case c ON c.id = r.crm_case_id
LEFT JOIN match_interest_pair pair ON pair.pair_key = r.pair_key
LEFT JOIN LATERAL (
    SELECT min(fu.scheduled_at) AS scheduled_at
    FROM crm_follow_up fu WHERE fu.crm_case_id = r.crm_case_id
      AND fu.status IN ('SCHEDULED', 'MISSED')
      AND starts_with(fu.purpose, concat('[REC:', r.id, '] Follow up on manual WhatsApp'))
) task ON true
WHERE r.current_status = 'AWAITING_FEEDBACK'
  AND coalesce(pair.mutual_state, 'NO_INTEREST') NOT IN ('INTEREST_WITHDRAWN', 'BLOCKED_OR_INELIGIBLE', 'FORMAL_LINKED')
UNION ALL
SELECT pair.id, pair.business_id,
       CASE pair.mutual_state WHEN 'AUTHORIZATION_PENDING' THEN 'FAMILY_CONSENT' ELSE 'MUTUAL_INTEREST_REVIEW' END,
       concat_ws(' / ', f.candidate_first_name, t.candidate_first_name), pair.mutual_state,
       CASE pair.mutual_state WHEN 'AUTHORIZATION_PENDING' THEN 'Request family confirmation'
           ELSE 'Verify mutual interest and eligibility' END,
       coalesce(a.priority, b.priority, 'MEDIUM'), NULL, a.assigned_employee_id, b.assigned_employee_id,
       CASE WHEN pair.formal_rishta_request_id IS NOT NULL THEN 'CUSTOMER_RISHTA' ELSE 'MATCH_INTEREST' END,
       NULL, p.id, p.business_id, NULL, NULL
FROM match_interest_pair pair
JOIN user_profile f ON f.id = pair.profile_a_id
JOIN user_profile t ON t.id = pair.profile_b_id
LEFT JOIN crm_operations_active_case a ON a.user_account_id = f.user_account_id
LEFT JOIN crm_operations_active_case b ON b.user_account_id = t.user_account_id
LEFT JOIN proposal p ON p.id = pair.formal_proposal_id
WHERE pair.mutual_state IN ('AUTHORIZATION_PENDING', 'BOTH_INTERESTED_VALIDATION_REQUIRED')
UNION ALL
SELECT p.id, p.business_id, work.category, p.summary, work.stage, work.action, p.priority,
       work.due_at, p.employee_id, p.alternate_employee_id, p.source_type, p.crm_case_id,
       p.id, p.business_id, p.from_profile_id, NULL
FROM crm_operations_relationship p
CROSS JOIN LATERAL (VALUES
   ('UNASSIGNED_RISHTA', p.status, 'Assign relationship owner', NULL::timestamptz,
       p.employee_id IS NULL AND p.alternate_employee_id IS NULL),
   ('MEETING_CONFIRMATION', p.meeting_status, 'Coordinate meeting confirmations', p.meeting_date,
       p.meeting_status IN ('PROPOSED', 'AWAITING_CONFIRMATION')),
   ('UPCOMING_MEETING', p.meeting_status, 'Prepare for family meeting', p.meeting_date, p.meeting_status = 'SCHEDULED'),
   ('ENGAGEMENT_CONFIRMATION', p.engagement_state, 'Coordinate engagement confirmations', p.engagement_proposed_date,
       p.engagement_state IN ('ENGAGEMENT_PROPOSED', 'ENGAGEMENT_CONFIRMATION_PENDING')),
   ('UPCOMING_ENGAGEMENT', p.engagement_state, 'Check engagement arrangements', p.engagement_fixed_date,
       p.engagement_state = 'ENGAGEMENT_DATE_FIXED'),
   ('NIKAH_CONFIRMATION', p.nikah_state, 'Coordinate Nikah date confirmations', p.nikah_proposed_date,
       p.nikah_state IN ('NIKAH_PROPOSED', 'NIKAH_CONFIRMATION_PENDING')),
   ('NIKAH_VERIFICATION', p.nikah_state, 'Review reported Nikah completion', NULL,
       p.nikah_verification_status = 'PENDING_REVIEW'),
   ('CLOSURE_REVIEW', p.status, 'Review relationship cancellation', NULL,
       p.status = 'CANCELLED' AND p.unreviewed_cancellation),
   ('PAUSED_REVIEW',
       CASE WHEN EXISTS (
           SELECT 1 FROM profile_availability_lock pal
           WHERE pal.profile_id IN (p.from_profile_id, p.to_profile_id)
             AND pal.state IN ('ACTIVE', 'PERMANENT')
       ) THEN 'PAUSED_PARTNER_CONFIRMED' ELSE 'PAUSED_REVIEW_REQUIRED' END,
       CASE WHEN EXISTS (
           SELECT 1 FROM profile_availability_lock pal
           WHERE pal.profile_id IN (p.from_profile_id, p.to_profile_id)
             AND pal.state IN ('ACTIVE', 'PERMANENT')
       ) THEN 'Paused while a profile is in a confirmed rishta — review or cancel'
         ELSE 'Blocking confirmation ended — choose Resume or Cancel' END,
       NULL::timestamptz,
       p.paused AND p.lifecycle_phase = 'ACTIVE')
) AS work(category, stage, action, due_at, applies)
WHERE work.applies
  AND (work.category = 'CLOSURE_REVIEW'
       OR (work.category = 'PAUSED_REVIEW' AND NOT p.blocked)
       OR (p.lifecycle_phase IN ('ACTIVE', 'CONFIRMED') AND NOT p.paused
           AND NOT p.blocked AND p.mutual_state <> 'INTEREST_WITHDRAWN'))
UNION ALL
SELECT r.id, r.business_id,
       CASE WHEN r.paused THEN 'PAUSED_REVIEW' ELSE 'INCOMING_RISHTA' END,
       concat_ws(' / ', f.candidate_first_name, t.candidate_first_name),
       CASE WHEN r.paused THEN
           CASE WHEN EXISTS (
               SELECT 1 FROM profile_availability_lock pal
               WHERE pal.profile_id IN (r.sender_profile_id, r.receiver_profile_id)
                 AND pal.state IN ('ACTIVE', 'PERMANENT')
           ) THEN 'PAUSED_PARTNER_CONFIRMED' ELSE 'PAUSED_REVIEW_REQUIRED' END
       ELSE r.status END,
       CASE WHEN r.paused THEN
           CASE WHEN EXISTS (
               SELECT 1 FROM profile_availability_lock pal
               WHERE pal.profile_id IN (r.sender_profile_id, r.receiver_profile_id)
                 AND pal.state IN ('ACTIVE', 'PERMANENT')
           ) THEN 'Pending rishta request paused while a profile is confirmed — review or cancel'
             ELSE 'Blocking confirmation ended on pending rishta request — choose Resume or Cancel' END
       ELSE 'Monitor pending family response' END,
       coalesce(a.priority, b.priority, 'MEDIUM'),
       NULL, a.assigned_employee_id, b.assigned_employee_id, 'CUSTOMER_RISHTA',
       NULL, NULL, NULL, r.sender_profile_id, NULL
FROM rishta_request r
JOIN user_profile f ON f.id = r.sender_profile_id
JOIN user_profile t ON t.id = r.receiver_profile_id
LEFT JOIN crm_operations_active_case a ON a.user_account_id = r.sender_user_id
LEFT JOIN crm_operations_active_case b ON b.user_account_id = r.receiver_user_id
WHERE r.status = 'PENDING' AND NOT EXISTS (SELECT 1 FROM proposal p WHERE p.rishta_request_id = r.id)
  AND NOT EXISTS (
      SELECT 1 FROM user_block ub
      WHERE (ub.blocker_user_id, ub.blocked_user_id) IN
            ((r.sender_user_id, r.receiver_user_id), (r.receiver_user_id, r.sender_user_id))
  )
UNION ALL
SELECT c.id, c.business_id, 'ASSIGNED_LEAD', f.candidate_first_name, c.stage, 'Contact newly assigned family',
       c.priority, c.next_follow_up_at, c.assigned_employee_id, NULL, coalesce(c.source, 'CRM_CASE'),
       c.id, NULL, NULL, f.id, NULL
FROM crm_case c JOIN user_profile f ON f.id = c.user_profile_id
WHERE c.assigned_employee_id IS NOT NULL AND c.stage IN ('NEW', 'CONTACT_PENDING')
  AND c.status IN ('OPEN', 'IN_PROGRESS', 'WAITING_FOR_FAMILY', 'WAITING_FOR_INTERNAL_REVIEW');

CREATE OR REPLACE VIEW crm_notification_obligation AS
SELECT q.id, q.category, q.proposal_id, q.case_id, q.employee_id, q.alternate_employee_id,
       CASE WHEN q.category = 'FOLLOW_UP' THEN q.due_at END AS visible_after,
       concat(q.category, ':', q.id, ':',
              CASE WHEN q.category IN ('FOLLOW_UP', 'MEETING_CONFIRMATION', 'ENGAGEMENT_CONFIRMATION',
                                       'NIKAH_CONFIRMATION', 'UPCOMING_MEETING', 'UPCOMING_ENGAGEMENT')
                   THEN extract(epoch FROM q.due_at)::text
                   WHEN q.category = 'PAUSED_REVIEW'
                   THEN concat(q.stage, ':', coalesce(extract(epoch FROM coalesce(paused_prop.paused_at, paused_req.paused_at))::text, '0'))
              END,
              CASE WHEN q.category IN ('FAMILY_CONSENT', 'MUTUAL_INTEREST_REVIEW') THEN
                   concat(extract(epoch FROM pair.side_a_decided_at), ':', extract(epoch FROM pair.side_b_decided_at))
              END) AS obligation_key
FROM crm_operations_work q
LEFT JOIN match_interest_pair pair ON q.category IN ('FAMILY_CONSENT', 'MUTUAL_INTEREST_REVIEW') AND pair.id = q.id
LEFT JOIN proposal paused_prop ON q.category = 'PAUSED_REVIEW' AND q.proposal_id IS NOT NULL AND paused_prop.id = q.id
LEFT JOIN rishta_request paused_req ON q.category = 'PAUSED_REVIEW' AND q.proposal_id IS NULL AND paused_req.id = q.id
WHERE q.category IN ('ASSIGNED_LEAD', 'FAMILY_CONSENT', 'MUTUAL_INTEREST_REVIEW', 'INCOMING_RISHTA',
                     'MEETING_CONFIRMATION', 'ENGAGEMENT_CONFIRMATION', 'NIKAH_CONFIRMATION',
                     'NIKAH_VERIFICATION', 'CLOSURE_REVIEW', 'PAUSED_REVIEW')
   OR (q.category = 'FOLLOW_UP' AND q.follow_up_status IN ('SCHEDULED', 'MISSED'));
