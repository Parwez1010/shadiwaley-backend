-- Task 6: Define agent-friendly work queue buckets in one authoritative SQL place.
-- Exposes crm_operations_work_group metadata and appends work_group / work_group_label to crm_operations_work
-- while keeping all existing 16 columns in exact order for dependent views (crm_notification_obligation).

CREATE OR REPLACE VIEW crm_operations_work_group AS
SELECT v.work_group, v.work_group_label, v.sort_order
FROM (VALUES
    ('NEEDS_OWNER'::text, 'Needs owner'::text, 1),
    ('FOLLOW_UPS_DUE'::text, 'Follow-ups due'::text, 2),
    ('WAITING_ON_FAMILY'::text, 'Waiting on family'::text, 3),
    ('MEETINGS_ENGAGEMENT'::text, 'Meetings and engagement'::text, 4),
    ('NIKAH_VERIFICATION'::text, 'Nikah and verification'::text, 5),
    ('ON_HOLD_REVIEWS'::text, 'On hold and reviews'::text, 6)
) AS v(work_group, work_group_label, sort_order);

CREATE OR REPLACE VIEW crm_operations_work AS
WITH base AS (
    SELECT q.*
    FROM crm_operations_queue q
    WHERE q.category <> 'CLOSURE_REVIEW'
      AND (q.category <> 'FOLLOW_UP' OR q.follow_up_status = 'COMPLETED' OR NOT EXISTS (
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
    WHERE p.status = 'CANCELLED' OR p.outcome IN ('BROKEN_CANCELLED', 'WITHDRAWN_OR_CLOSED')
), categorized AS (
    SELECT base.*,
           CASE
               WHEN base.category IN ('UNASSIGNED_RISHTA', 'ASSIGNED_LEAD') THEN 'NEEDS_OWNER'
               WHEN base.category IN ('FOLLOW_UP', 'PROFILE_FEEDBACK') THEN 'FOLLOW_UPS_DUE'
               WHEN base.category IN ('INCOMING_RISHTA', 'FAMILY_CONSENT', 'MUTUAL_INTEREST_REVIEW') THEN 'WAITING_ON_FAMILY'
               WHEN base.category IN ('MEETING_CONFIRMATION', 'UPCOMING_MEETING', 'ENGAGEMENT_CONFIRMATION', 'UPCOMING_ENGAGEMENT') THEN 'MEETINGS_ENGAGEMENT'
               WHEN base.category IN ('NIKAH_CONFIRMATION', 'NIKAH_VERIFICATION') THEN 'NIKAH_VERIFICATION'
               ELSE 'ON_HOLD_REVIEWS'
           END AS mapped_group
    FROM base
)
SELECT c.id, c.business_id, c.category, c.summary, c.stage, c.action, c.priority,
       c.due_at, c.employee_id, c.alternate_employee_id, c.source, c.case_id,
       c.proposal_id, c.proposal_business_id, c.profile_id, c.follow_up_status,
       wg.work_group, wg.work_group_label
FROM categorized c
JOIN crm_operations_work_group wg ON wg.work_group = c.mapped_group;

CREATE OR REPLACE FUNCTION notify_customer_formal_proposal() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    recipient uuid;
    preview text;
    delivery text;
BEGIN
    IF NEW.rishta_request_id IS NOT NULL OR NEW.source_type = 'CUSTOMER_RISHTA' THEN
        RETURN NEW;
    END IF;
    IF TG_OP = 'INSERT' THEN
        IF current_setting('qabiltu.suppress_proposal_insert_notification', true) = 'true' THEN
            RETURN NEW;
        END IF;
        recipient := NEW.to_profile_id;
        preview := 'A new Rishta is awaiting your review.';
        delivery := concat('proposal:', NEW.id, ':incoming');
    ELSIF NEW.status IS DISTINCT FROM OLD.status AND NEW.status IN ('ACCEPTED', 'REJECTED', 'NOT_INTERESTED') THEN
        recipient := NEW.from_profile_id;
        preview := 'A response is available for your Rishta.';
        delivery := concat('proposal:', NEW.id, ':', NEW.status);
    END IF;
    IF preview IS NOT NULL THEN
        INSERT INTO user_notification (user_account_id, type, title, message, action_url, reference_id, delivery_key)
        SELECT up.user_account_id, 'RELATIONSHIP_UPDATE', 'Rishta update', preview,
               '/customer/rishtas', NEW.id, delivery
        FROM user_profile up WHERE up.id = recipient
        ON CONFLICT (user_account_id, delivery_key) WHERE delivery_key IS NOT NULL DO NOTHING;
    END IF;
    RETURN NEW;
END;
$$;
