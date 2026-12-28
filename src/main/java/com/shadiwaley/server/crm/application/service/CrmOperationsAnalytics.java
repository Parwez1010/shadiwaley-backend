package com.shadiwaley.server.crm.application.service;

final class CrmOperationsAnalytics {
    private static final String COHORTS = """
            WITH families AS (
                SELECT ua.id, ua.created_at
                FROM user_account ua
                LEFT JOIN parent_profile location ON location.user_account_id = ua.id
                LEFT JOIN crm_operations_active_case owner ON owner.user_account_id = ua.id
                WHERE (CAST(:employee AS uuid) IS NULL OR owner.assigned_employee_id = :employee)
                  AND (CAST(:district AS text) IS NULL OR lower(location.district) = lower(:district))
                  AND (CAST(:state AS text) IS NULL OR lower(location.state) = lower(:state))
            ), relationships AS (
                SELECT r.*
                FROM crm_operations_relationship r
                WHERE (CAST(:employee AS uuid) IS NULL OR :employee IN (r.employee_id, r.alternate_employee_id))
                  AND (CAST(:from AS timestamptz) IS NULL OR r.created_at >= :from)
                  AND (CAST(:to AS timestamptz) IS NULL OR r.created_at < :to)
                  AND (CAST(:channel AS text) IS NULL OR :channel =
                       CASE WHEN r.source_type = 'CUSTOMER_RISHTA' THEN 'SELF_SERVICE'
                            WHEN r.source_type IS NULL THEN 'UNKNOWN' ELSE 'CRM_ASSISTED' END)
                  AND (CAST(:outcome AS text) IS NULL OR r.outcome = :outcome)
                  AND (CAST(:stage AS text) IS NULL OR :stage IN
                       (r.status, r.meeting_status, r.engagement_state, r.nikah_state))
                  AND ((CAST(:district AS text) IS NULL AND CAST(:state AS text) IS NULL) OR EXISTS (
                        SELECT 1 FROM parent_profile location
                        WHERE location.user_account_id IN (r.from_user_id, r.to_user_id)
                          AND (CAST(:district AS text) IS NULL OR lower(location.district) = lower(:district))
                          AND (CAST(:state AS text) IS NULL OR lower(location.state) = lower(:state))
                  ))
            ), recommendations AS (
                SELECT r.*, f.id AS family_id
                FROM crm_match_recommendation r
                JOIN user_profile up ON up.id = r.customer_profile_id
                JOIN families f ON f.id = up.user_account_id
                WHERE (CAST(:from AS timestamptz) IS NULL OR r.created_at >= :from)
                  AND (CAST(:to AS timestamptz) IS NULL OR r.created_at < :to)
                  AND (CAST(:channel AS text) IS NULL OR :channel = 'CRM_ASSISTED')
            ), interest_pairs AS (
                SELECT pair.id, pair.channel, pair.mutual_state FROM crm_interest_attribution pair
                JOIN user_profile a ON a.id = pair.profile_a_id
                JOIN user_profile b ON b.id = pair.profile_b_id
                WHERE EXISTS (SELECT 1 FROM families f WHERE f.id IN (a.user_account_id, b.user_account_id))
                  AND (CAST(:from AS timestamptz) IS NULL OR pair.created_at >= :from)
                  AND (CAST(:to AS timestamptz) IS NULL OR pair.created_at < :to)
                  AND (CAST(:channel AS text) IS NULL OR pair.channel = :channel)
            ), mutual_pairs AS (
                SELECT id, channel FROM interest_pairs
                WHERE mutual_state IN ('AUTHORIZATION_PENDING', 'BOTH_INTERESTED_VALIDATION_REQUIRED',
                                       'ELIGIBLE_FOR_FORMAL', 'FORMAL_LINKED')
            )
            """;

    static final String DASHBOARD = COHORTS + """
            , proposal_counts AS (
                SELECT count(*) AS formal,
                       count(*) FILTER (WHERE paused) AS paused_displaced,
                       count(*) FILTER (WHERE outcome = 'ACTIVE' AND meeting_status = 'SCHEDULED') AS meetings,
                       count(*) FILTER (WHERE outcome = 'ACTIVE' AND engagement_state = 'ENGAGEMENT_DATE_FIXED') AS engagement_fixed,
                       count(*) FILTER (WHERE engagement_state = 'ENGAGEMENT_COMPLETED') AS engagement_completed,
                       count(*) FILTER (WHERE outcome = 'ACTIVE' AND nikah_state = 'NIKAH_DATE_FIXED') AS nikah_scheduled,
                       count(*) FILTER (WHERE outcome = 'ACTIVE' AND nikah_verification_status = 'PENDING_REVIEW') AS nikah_review,
                       count(*) FILTER (WHERE outcome = 'SUCCESSFULLY_COMPLETED' AND nikah_verification_status = 'VERIFIED'
                                           AND nikah_verified_at IS NOT NULL) AS successful,
                       count(*) FILTER (WHERE outcome IN ('BROKEN_CANCELLED', 'WITHDRAWN_OR_CLOSED')
                                            OR status = 'CANCELLED') AS broken
                FROM relationships
            ), recommendation_counts AS (
                SELECT count(*) FILTER (WHERE current_status IN ('PREPARED', 'MAYBE', 'NEED_MORE_INFO')) AS pending,
                       count(DISTINCT family_id) FILTER (WHERE first_shared_at IS NOT NULL) AS shared,
                       count(DISTINCT family_id) FILTER (WHERE current_status = 'AWAITING_FEEDBACK') AS feedback
                FROM recommendations
            )
            SELECT metric.key, metric.count
            FROM proposal_counts p CROSS JOIN recommendation_counts r
            CROSS JOIN LATERAL (VALUES
                ('ACTIVE_FAMILIES', (SELECT count(*) FROM crm_operations_active_case a JOIN families f ON f.id = a.user_account_id)),
                ('NEW_LEADS', (SELECT count(DISTINCT c.user_account_id) FROM crm_case c JOIN families f ON f.id = c.user_account_id
                   WHERE c.stage = 'NEW' AND (CAST(:from AS timestamptz) IS NULL OR c.created_at >= :from)
                     AND (CAST(:to AS timestamptz) IS NULL OR c.created_at < :to))),
                ('PENDING_RECOMMENDATIONS', r.pending), ('FAMILIES_SHARED', r.shared), ('AWAITING_FEEDBACK', r.feedback),
                ('MUTUAL_INTEREST', (SELECT count(*) FROM mutual_pairs)), ('FORMAL_PROPOSALS', p.formal),
                ('PAUSED_DISPLACED', p.paused_displaced),
                ('MIXED_PRE_FORMAL_PAIRS', (SELECT count(*) FROM interest_pairs WHERE channel = 'MIXED')),
                ('UNKNOWN_PRE_FORMAL_PAIRS', (SELECT count(*) FROM interest_pairs WHERE channel = 'UNKNOWN')),
                ('MEETINGS_SCHEDULED', p.meetings), ('ENGAGEMENTS_FIXED', p.engagement_fixed),
                ('ENGAGEMENTS_COMPLETED', p.engagement_completed), ('NIKAH_SCHEDULED', p.nikah_scheduled),
                ('NIKAH_REVIEW', p.nikah_review), ('VERIFIED_CLOSURES', p.successful), ('BROKEN_CANCELLED', p.broken),
                ('OVERDUE_FOLLOW_UPS', (SELECT count(*) FROM crm_operations_work q
                   WHERE (q.category = 'FOLLOW_UP' AND q.follow_up_status <> 'COMPLETED'
                          OR q.category = 'PROFILE_FEEDBACK') AND q.due_at < :now
                     AND (CAST(:employee AS uuid) IS NULL OR q.employee_id = :employee)))
            ) metric(key, count)
            """;

    static final String FUNNEL = COHORTS + """
            , formal_flags AS (
                SELECT (r.status = 'ACCEPTED' OR EXISTS (
                           SELECT 1 FROM proposal_status_history h WHERE h.proposal_id = r.id AND h.status = 'ACCEPTED')) AS is_accepted,
                       EXISTS (SELECT 1 FROM relationship_meeting m WHERE m.proposal_id = r.id) AS has_meeting,
                       'ENGAGEMENT_DATE_FIXED' = ANY(milestone.events) AS has_eng_fixed,
                       'ENGAGEMENT_COMPLETED' = ANY(milestone.events) AS has_eng_completed,
                       'NIKAH_DATE_FIXED' = ANY(milestone.events) AS has_nikah_fixed,
                       (r.nikah_verification_status = 'VERIFIED' AND r.nikah_verified_at IS NOT NULL) AS has_verified,
                       (r.outcome = 'SUCCESSFULLY_COMPLETED' AND r.nikah_verification_status = 'VERIFIED'
                           AND r.nikah_verified_at IS NOT NULL) AS has_successful
                FROM relationships r
                CROSS JOIN LATERAL (
                    SELECT array_agg(DISTINCT event_type) AS events FROM relationship_milestone_event
                    WHERE proposal_id = r.id AND event_type IN ('ENGAGEMENT_DATE_FIXED','ENGAGEMENT_COMPLETED','NIKAH_DATE_FIXED')
                ) milestone
                WHERE NOT r.paused
            ), formal_steps AS (
                SELECT count(*) AS formal,
                       count(*) FILTER (WHERE is_accepted OR has_eng_fixed OR has_eng_completed OR has_nikah_fixed OR has_verified OR has_successful) AS accepted,
                       count(*) FILTER (WHERE (is_accepted AND has_meeting) OR has_eng_fixed OR has_eng_completed OR has_nikah_fixed OR has_verified OR has_successful) AS meeting,
                       count(*) FILTER (WHERE has_eng_fixed OR has_eng_completed OR has_nikah_fixed OR has_verified OR has_successful) AS engagement_fixed,
                       count(*) FILTER (WHERE has_eng_completed OR has_nikah_fixed OR has_verified OR has_successful) AS engagement_completed,
                       count(*) FILTER (WHERE has_nikah_fixed OR has_verified OR has_successful) AS nikah_scheduled,
                       count(*) FILTER (WHERE has_verified OR has_successful) AS verified,
                       count(*) FILTER (WHERE has_successful) AS successful
                FROM formal_flags
            )
            SELECT step.key, step.count,
                   CASE WHEN step.position BETWEEN 5 AND 12 THEN s.formal END AS cohort_size,
                   CASE WHEN step.position BETWEEN 5 AND 12 THEN round(step.count * 100.0 / nullif(s.formal, 0), 1) END
            FROM formal_steps s
            CROSS JOIN LATERAL (VALUES
                (1, 'REGISTRATION', (SELECT count(*) FROM families
                  WHERE (CAST(:from AS timestamptz) IS NULL OR created_at >= :from)
                    AND (CAST(:to AS timestamptz) IS NULL OR created_at < :to))),
                (2, 'DISCOVERY_SHARING', (SELECT count(DISTINCT family_id) FROM recommendations WHERE first_shared_at IS NOT NULL)),
                (3, 'INTEREST', (SELECT count(*) FROM interest_pairs pair
                    WHERE pair.mutual_state IN ('FAMILY_A_INTERESTED', 'FAMILY_B_INTERESTED', 'AUTHORIZATION_PENDING',
                         'BOTH_INTERESTED_VALIDATION_REQUIRED', 'ELIGIBLE_FOR_FORMAL', 'FORMAL_LINKED'))),
                (4, 'MUTUAL_INTEREST', (SELECT count(*) FROM mutual_pairs)),
                (5, 'FORMAL_RISHTA', s.formal), (6, 'PROPOSAL_ACCEPTED', s.accepted),
                (7, 'FAMILY_MEETING', s.meeting), (8, 'ENGAGEMENT_FIXED', s.engagement_fixed),
                (9, 'ENGAGEMENT_COMPLETED', s.engagement_completed), (10, 'NIKAH_SCHEDULED', s.nikah_scheduled),
                (11, 'NIKAH_VERIFIED', s.verified), (12, 'SUCCESSFUL_CLOSURE', s.successful)
            ) step(position, key, count)
            ORDER BY step.position
            """;

    private CrmOperationsAnalytics() {}
}
