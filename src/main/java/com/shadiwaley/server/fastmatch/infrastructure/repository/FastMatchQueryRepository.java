package com.shadiwaley.server.fastmatch.infrastructure.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class FastMatchQueryRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public record FamilyRow(
            UUID crmCaseId,
            String crmCaseBusinessId,
            UUID profileId,
            String profileDisplayId,
            UUID userId,
            String candidateName,
            String side,
            Integer age,
            String district,
            String state,
            String maslak,
            String education,
            String caseStage,
            String caseStatus,
            UUID assignedEmployeeId,
            String assignedEmployeeName,
            boolean lockedInConfirmedRishta,
            long shortlistCount
    ) {}

    public record RankedCandidateRow(
            UUID profileId,
            UUID userId,
            String displayId,
            String candidateName,
            String parentName,
            String parentPhone,
            String side,
            Integer age,
            String district,
            String state,
            String caste,
            String maslak,
            String education,
            String professionType,
            String professionTitle,
            String familyType,
            String profileStatus,
            Integer completionPct,
            int score,
            boolean agePrefMatched,
            boolean closeAgeMatched,
            boolean districtMatched,
            boolean maslakMatched,
            boolean educationMatched,
            boolean casteMatched,
            boolean familyTypeMatched,
            boolean shortlisted,
            UUID shortlistId,
            UUID recommendationId,
            Integer shareCount,
            String lastFeedbackStatus,
            UUID mutualPairId,
            String mutualPairBusinessId,
            String mutualState
    ) {}

    public record RankedCandidatePage(List<RankedCandidateRow> rows, long total) {}

    public record ShortlistRow(
            UUID shortlistId,
            UUID customerProfileId,
            String customerDisplayId,
            String customerName,
            UUID candidateProfileId,
            String candidateDisplayId,
            String candidateName,
            Integer candidateAge,
            String candidateDistrict,
            String candidateMaslak,
            String candidateEducation,
            UUID crmCaseId,
            String crmCaseBusinessId,
            String status,
            Integer matchScore,
            String whyThisMatch,
            String note,
            String addedByName,
            Instant createdAt,
            Instant updatedAt,
            UUID recommendationId,
            Integer shareCount,
            String mutualState
    ) {}

    public record ShortlistPage(List<ShortlistRow> rows, long total) {}

    public List<FamilyRow> findFamiliesForAgent(UUID scopedEmployeeId, String search, int limit) {
        String cleanSearch = search != null && !search.isBlank() ? search.trim() : null;
        String sql = """
                SELECT DISTINCT ON (up.id)
                       c.id AS crm_case_id,
                       c.business_id AS crm_case_business_id,
                       up.id AS profile_id,
                       up.display_id AS profile_display_id,
                       ua.id AS user_id,
                       up.candidate_first_name AS candidate_name,
                       ua.side AS side,
                       up.candidate_age AS age,
                       pp.district AS district,
                       pp.state AS state,
                       pp.maslak AS maslak,
                       up.education AS education,
                       c.stage AS case_stage,
                       c.status AS case_status,
                       c.assigned_employee_id AS assigned_employee_id,
                       emp.full_name AS assigned_employee_name,
                       EXISTS (
                           SELECT 1 FROM profile_unavailable_status pus
                           WHERE pus.profile_id = up.id
                       ) AS locked_in_confirmed_rishta,
                       (
                           SELECT COUNT(*) FROM crm_match_shortlist s
                           WHERE s.customer_profile_id = up.id AND s.status = 'SHORTLISTED'
                       ) AS shortlist_count,
                       c.updated_at AS sort_ts
                FROM crm_case c
                JOIN user_profile up ON up.id = c.user_profile_id
                JOIN user_account ua ON ua.id = c.user_account_id
                LEFT JOIN parent_profile pp ON pp.user_account_id = ua.id
                LEFT JOIN employee_account emp ON emp.id = c.assigned_employee_id
                WHERE c.status IN ('OPEN', 'IN_PROGRESS', 'WAITING_FOR_FAMILY', 'WAITING_FOR_INTERNAL_REVIEW')
                  AND (CAST(:empId AS uuid) IS NULL OR c.assigned_employee_id = CAST(:empId AS uuid))
                  AND (CAST(:search AS text) IS NULL
                       OR upper(up.display_id) = upper(:search)
                       OR upper(c.business_id) = upper(:search)
                       OR lower(coalesce(up.candidate_first_name, '')) LIKE concat('%', lower(:search), '%')
                       OR lower(coalesce(pp.district, '')) LIKE concat('%', lower(:search), '%')
                       OR lower(coalesce(pp.maslak, '')) LIKE concat('%', lower(:search), '%'))
                ORDER BY up.id, c.updated_at DESC
                """;
        String outer = "SELECT * FROM (" + sql + ") f ORDER BY f.locked_in_confirmed_rishta ASC, f.sort_ts DESC LIMIT :limit";
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("empId", scopedEmployeeId)
                .addValue("search", cleanSearch)
                .addValue("limit", Math.clamp(limit, 1, 100));

        return jdbc.query(outer, params, (rs, rowNum) -> new FamilyRow(
                getUuid(rs, "crm_case_id"),
                rs.getString("crm_case_business_id"),
                getUuid(rs, "profile_id"),
                rs.getString("profile_display_id"),
                getUuid(rs, "user_id"),
                rs.getString("candidate_name"),
                rs.getString("side"),
                getInteger(rs, "age"),
                rs.getString("district"),
                rs.getString("state"),
                rs.getString("maslak"),
                rs.getString("education"),
                rs.getString("case_stage"),
                rs.getString("case_status"),
                getUuid(rs, "assigned_employee_id"),
                rs.getString("assigned_employee_name"),
                rs.getBoolean("locked_in_confirmed_rishta"),
                rs.getLong("shortlist_count")
        ));
    }

    public RankedCandidatePage findRankedSuggestions(
            UUID sourceProfileId,
            UUID sourceUserId,
            String sourceSide,
            Integer sourceAge,
            String sourceDistrict,
            String sourceState,
            String sourceMaslak,
            String sourceCaste,
            String sourceEducation,
            Integer prefMinAge,
            Integer prefMaxAge,
            String prefDistrict,
            String prefState,
            String prefMaslak,
            String prefCaste,
            String prefEducation,
            String prefFamilyType,
            String search,
            String filterDistrict,
            String filterMaslak,
            String filterEducation,
            Integer filterMinAge,
            Integer filterMaxAge,
            Boolean verifiedOnly,
            Boolean shortlistedOnly,
            int page,
            int size
    ) {
        String scoreExpr = """
                LEAST(100,
                    (CASE
                        WHEN CAST(:prefMinAge AS integer) IS NOT NULL AND CAST(:prefMaxAge AS integer) IS NOT NULL
                             AND up.candidate_age BETWEEN CAST(:prefMinAge AS integer) AND CAST(:prefMaxAge AS integer) THEN 25
                        ELSE 0
                    END)
                    + (CASE
                        WHEN CAST(:prefDistrict AS text) IS NOT NULL
                             AND lower(trim(coalesce(tp.district, ''))) = lower(trim(:prefDistrict)) THEN 20
                        ELSE 0
                    END)
                    + (CASE
                        WHEN CAST(:prefMaslak AS text) IS NOT NULL
                             AND lower(trim(coalesce(tp.maslak, ''))) = lower(trim(:prefMaslak)) THEN 20
                        ELSE 0
                    END)
                    + (CASE
                        WHEN CAST(:prefEducation AS text) IS NOT NULL
                             AND lower(trim(coalesce(up.education, ''))) = lower(trim(:prefEducation)) THEN 15
                        ELSE 0
                    END)
                    + (CASE
                        WHEN CAST(:prefCaste AS text) IS NOT NULL
                             AND lower(trim(coalesce(tp.caste, ''))) = lower(trim(:prefCaste)) THEN 10
                        ELSE 0
                    END)
                    + (CASE
                        WHEN CAST(:prefFamilyType AS text) IS NOT NULL
                             AND lower(trim(coalesce(up.family_type, ''))) = lower(trim(:prefFamilyType)) THEN 5
                        ELSE 0
                    END)
                    + (CASE
                        WHEN CAST(:prefState AS text) IS NOT NULL
                             AND lower(trim(coalesce(tp.state, ''))) = lower(trim(:prefState)) THEN 5
                        ELSE 0
                    END)
                    + (CASE
                        WHEN up.profile_status = 'VERIFIED' THEN 5
                        WHEN coalesce(up.completion_pct, 0) >= 80 THEN 3
                        ELSE 0
                    END)
                )
                """;

        String fromAndWhere = """
                FROM user_profile up
                JOIN user_account ua ON ua.id = up.user_account_id
                LEFT JOIN parent_profile tp ON tp.user_account_id = ua.id
                LEFT JOIN crm_match_shortlist sl
                       ON sl.customer_profile_id = CAST(:sourceProfileId AS uuid)
                      AND sl.candidate_profile_id = up.id
                      AND sl.status = 'SHORTLISTED'
                LEFT JOIN crm_match_recommendation rec
                       ON rec.customer_profile_id = CAST(:sourceProfileId AS uuid)
                      AND rec.candidate_profile_id = up.id
                LEFT JOIN match_interest_pair mip
                       ON mip.pair_key = concat(least(CAST(:sourceProfileId AS uuid), up.id), ':', greatest(CAST(:sourceProfileId AS uuid), up.id))
                WHERE ua.side <> :sourceSide
                  AND ua.account_status = 'ACTIVE'
                  AND up.id <> CAST(:sourceProfileId AS uuid)
                  AND ((CAST(:verifiedOnly AS boolean) IS TRUE AND up.profile_status = 'VERIFIED')
                       OR ((CAST(:verifiedOnly AS boolean) IS NOT TRUE) AND up.profile_status IN ('LIVE', 'VERIFIED')))
                  AND NOT EXISTS (
                      SELECT 1 FROM profile_unavailable_status pus
                      WHERE pus.profile_id = up.id
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM user_block ub
                      WHERE (ub.blocker_user_id = CAST(:sourceUserId AS uuid) AND ub.blocked_user_id = ua.id)
                         OR (ub.blocker_user_id = ua.id AND ub.blocked_user_id = CAST(:sourceUserId AS uuid))
                  )
                  AND coalesce(upper(tp.consent_status), '') <> 'WITHDRAWN'
                  AND (mip.id IS NULL OR mip.mutual_state <> 'INTEREST_WITHDRAWN')
                  AND NOT EXISTS (
                      SELECT 1 FROM family_consent_authorization fca
                      WHERE fca.pair_key = concat(least(CAST(:sourceProfileId AS uuid), up.id), ':', greatest(CAST(:sourceProfileId AS uuid), up.id))
                        AND fca.status = 'WITHDRAWN'
                        AND NOT EXISTS (
                            SELECT 1 FROM family_consent_authorization newer
                            WHERE newer.pair_key = fca.pair_key
                              AND newer.authorizing_profile_id = fca.authorizing_profile_id
                              AND newer.status = 'ACTIVE'
                              AND newer.authorized_at > fca.authorized_at
                        )
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM family_consent_authorization prof_wd
                      WHERE prof_wd.authorizing_profile_id = up.id
                        AND prof_wd.pair_key IS NULL
                        AND prof_wd.status = 'WITHDRAWN'
                        AND NOT EXISTS (
                            SELECT 1 FROM family_consent_authorization prof_ok
                            WHERE prof_ok.authorizing_profile_id = up.id
                              AND prof_ok.pair_key IS NULL
                              AND prof_ok.status = 'ACTIVE'
                              AND prof_ok.authorized_at > prof_wd.authorized_at
                        )
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM proposal p
                      WHERE (p.from_profile_id = CAST(:sourceProfileId AS uuid) AND p.to_profile_id = up.id)
                         OR (p.from_profile_id = up.id AND p.to_profile_id = CAST(:sourceProfileId AS uuid))
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM rishta_request rr
                      WHERE rr.status IN ('PENDING', 'ACCEPTED')
                        AND ((rr.sender_profile_id = CAST(:sourceProfileId AS uuid) AND rr.receiver_profile_id = up.id)
                          OR (rr.sender_profile_id = up.id AND rr.receiver_profile_id = CAST(:sourceProfileId AS uuid)))
                  )
                  AND (CAST(:search AS text) IS NULL
                       OR upper(up.display_id) = upper(:search)
                       OR lower(coalesce(up.candidate_first_name, '')) LIKE concat('%', lower(:search), '%')
                       OR lower(coalesce(tp.parent_name, '')) LIKE concat('%', lower(:search), '%')
                       OR lower(coalesce(tp.district, '')) LIKE concat('%', lower(:search), '%')
                       OR lower(coalesce(tp.maslak, '')) LIKE concat('%', lower(:search), '%')
                       OR lower(coalesce(up.education, '')) LIKE concat('%', lower(:search), '%'))
                  AND (CAST(:filterDistrict AS text) IS NULL OR lower(trim(coalesce(tp.district, ''))) = lower(trim(:filterDistrict)))
                  AND (CAST(:filterMaslak AS text) IS NULL OR lower(trim(coalesce(tp.maslak, ''))) = lower(trim(:filterMaslak)))
                  AND (CAST(:filterEducation AS text) IS NULL OR lower(trim(coalesce(up.education, ''))) = lower(trim(:filterEducation)))
                  AND (CAST(:filterMinAge AS integer) IS NULL OR up.candidate_age >= CAST(:filterMinAge AS integer))
                  AND (CAST(:filterMaxAge AS integer) IS NULL OR up.candidate_age <= CAST(:filterMaxAge AS integer))
                  AND (CAST(:shortlistedOnly AS boolean) IS NOT TRUE OR sl.id IS NOT NULL)
                """;

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("sourceProfileId", sourceProfileId)
                .addValue("sourceUserId", sourceUserId)
                .addValue("sourceSide", sourceSide)
                .addValue("sourceAge", sourceAge)
                .addValue("sourceDistrict", clean(sourceDistrict))
                .addValue("sourceState", clean(sourceState))
                .addValue("sourceMaslak", clean(sourceMaslak))
                .addValue("sourceCaste", clean(sourceCaste))
                .addValue("sourceEducation", clean(sourceEducation))
                .addValue("prefMinAge", prefMinAge)
                .addValue("prefMaxAge", prefMaxAge)
                .addValue("prefDistrict", clean(prefDistrict))
                .addValue("prefState", clean(prefState))
                .addValue("prefMaslak", clean(prefMaslak))
                .addValue("prefCaste", clean(prefCaste))
                .addValue("prefEducation", clean(prefEducation))
                .addValue("prefFamilyType", clean(prefFamilyType))
                .addValue("search", clean(search))
                .addValue("filterDistrict", clean(filterDistrict))
                .addValue("filterMaslak", clean(filterMaslak))
                .addValue("filterEducation", clean(filterEducation))
                .addValue("filterMinAge", filterMinAge)
                .addValue("filterMaxAge", filterMaxAge)
                .addValue("verifiedOnly", verifiedOnly)
                .addValue("shortlistedOnly", shortlistedOnly)
                .addValue("limit", size)
                .addValue("offset", (long) page * size);

        Long totalObj = jdbc.queryForObject("SELECT COUNT(*) " + fromAndWhere, params, Long.class);
        long total = totalObj != null ? totalObj : 0L;

        if (total == 0) {
            return new RankedCandidatePage(List.of(), 0L);
        }

        String selectSql = """
                SELECT up.id AS profile_id,
                       ua.id AS user_id,
                       up.display_id AS display_id,
                       up.candidate_first_name AS candidate_name,
                       tp.parent_name AS parent_name,
                       tp.parent_phone AS parent_phone,
                       ua.side AS side,
                       up.candidate_age AS age,
                       tp.district AS district,
                       tp.state AS state,
                       tp.caste AS caste,
                       tp.maslak AS maslak,
                       up.education AS education,
                       up.profession_type AS profession_type,
                       up.profession_title AS profession_title,
                       up.family_type AS family_type,
                       up.profile_status AS profile_status,
                       up.completion_pct AS completion_pct,
                       """ + scoreExpr + """
                       AS computed_score,
                       (CAST(:prefMinAge AS integer) IS NOT NULL AND CAST(:prefMaxAge AS integer) IS NOT NULL
                            AND up.candidate_age BETWEEN CAST(:prefMinAge AS integer) AND CAST(:prefMaxAge AS integer)) AS age_pref_matched,
                       false AS close_age_matched,
                       (CAST(:prefDistrict AS text) IS NOT NULL AND lower(trim(coalesce(tp.district, ''))) = lower(trim(:prefDistrict))) AS district_matched,
                       (CAST(:prefMaslak AS text) IS NOT NULL AND lower(trim(coalesce(tp.maslak, ''))) = lower(trim(:prefMaslak))) AS maslak_matched,
                       (CAST(:prefEducation AS text) IS NOT NULL AND lower(trim(coalesce(up.education, ''))) = lower(trim(:prefEducation))) AS education_matched,
                       (CAST(:prefCaste AS text) IS NOT NULL AND lower(trim(coalesce(tp.caste, ''))) = lower(trim(:prefCaste))) AS caste_matched,
                       (CAST(:prefFamilyType AS text) IS NOT NULL AND lower(trim(coalesce(up.family_type, ''))) = lower(trim(:prefFamilyType))) AS family_type_matched,
                       (sl.id IS NOT NULL) AS shortlisted,
                       sl.id AS shortlist_id,
                       rec.id AS recommendation_id,
                       rec.share_count AS share_count,
                       rec.current_status AS last_feedback_status,
                       mip.id AS mutual_pair_id,
                       mip.business_id AS mutual_pair_business_id,
                       coalesce(mip.mutual_state, 'NO_INTEREST') AS mutual_state
                """ + fromAndWhere + """
                ORDER BY computed_score DESC, up.completion_pct DESC NULLS LAST, up.created_at DESC
                LIMIT :limit OFFSET :offset
                """;

        List<RankedCandidateRow> rows = jdbc.query(selectSql, params, (rs, rowNum) -> new RankedCandidateRow(
                getUuid(rs, "profile_id"),
                getUuid(rs, "user_id"),
                rs.getString("display_id"),
                rs.getString("candidate_name"),
                rs.getString("parent_name"),
                rs.getString("parent_phone"),
                rs.getString("side"),
                getInteger(rs, "age"),
                rs.getString("district"),
                rs.getString("state"),
                rs.getString("caste"),
                rs.getString("maslak"),
                rs.getString("education"),
                rs.getString("profession_type"),
                rs.getString("profession_title"),
                rs.getString("family_type"),
                rs.getString("profile_status"),
                getInteger(rs, "completion_pct"),
                rs.getInt("computed_score"),
                rs.getBoolean("age_pref_matched"),
                rs.getBoolean("close_age_matched"),
                rs.getBoolean("district_matched"),
                rs.getBoolean("maslak_matched"),
                rs.getBoolean("education_matched"),
                rs.getBoolean("caste_matched"),
                rs.getBoolean("family_type_matched"),
                rs.getBoolean("shortlisted"),
                getUuid(rs, "shortlist_id"),
                getUuid(rs, "recommendation_id"),
                getInteger(rs, "share_count"),
                rs.getString("last_feedback_status"),
                getUuid(rs, "mutual_pair_id"),
                rs.getString("mutual_pair_business_id"),
                rs.getString("mutual_state")
        ));
        return new RankedCandidatePage(rows, total);
    }

    public ShortlistPage findShortlist(UUID scopedEmployeeId, UUID customerProfileId, String search, int page, int size) {
        String fromAndWhere = """
                FROM crm_match_shortlist sl
                JOIN user_profile cust ON cust.id = sl.customer_profile_id
                JOIN user_profile cand ON cand.id = sl.candidate_profile_id
                LEFT JOIN parent_profile cp ON cp.user_account_id = cand.user_account_id
                LEFT JOIN crm_case cc ON cc.id = sl.crm_case_id
                LEFT JOIN crm_match_recommendation rec ON rec.id = coalesce(sl.recommendation_id, (
                    SELECT r2.id FROM crm_match_recommendation r2
                    WHERE r2.customer_profile_id = sl.customer_profile_id AND r2.candidate_profile_id = sl.candidate_profile_id
                    LIMIT 1
                ))
                LEFT JOIN match_interest_pair mip ON mip.pair_key = sl.pair_key
                WHERE sl.status = 'SHORTLISTED'
                  AND (CAST(:customerProfileId AS uuid) IS NULL OR sl.customer_profile_id = CAST(:customerProfileId AS uuid))
                  AND (CAST(:empId AS uuid) IS NULL OR sl.added_by_employee_id = CAST(:empId AS uuid) OR cc.assigned_employee_id = CAST(:empId AS uuid))
                  AND NOT EXISTS (
                      SELECT 1 FROM profile_unavailable_status pus
                      WHERE pus.profile_id IN (sl.customer_profile_id, sl.candidate_profile_id)
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM proposal p
                      WHERE (p.from_profile_id = sl.customer_profile_id AND p.to_profile_id = sl.candidate_profile_id)
                         OR (p.from_profile_id = sl.candidate_profile_id AND p.to_profile_id = sl.customer_profile_id)
                  )
                  AND (CAST(:search AS text) IS NULL
                       OR upper(cust.display_id) = upper(:search)
                       OR upper(cand.display_id) = upper(:search)
                       OR lower(coalesce(cust.candidate_first_name, '')) LIKE concat('%', lower(:search), '%')
                       OR lower(coalesce(cand.candidate_first_name, '')) LIKE concat('%', lower(:search), '%')
                       OR lower(coalesce(cp.district, '')) LIKE concat('%', lower(:search), '%'))
                """;

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("empId", scopedEmployeeId)
                .addValue("customerProfileId", customerProfileId)
                .addValue("search", clean(search))
                .addValue("limit", size)
                .addValue("offset", (long) page * size);

        Long totalObj = jdbc.queryForObject("SELECT COUNT(*) " + fromAndWhere, params, Long.class);
        long total = totalObj != null ? totalObj : 0L;
        if (total == 0) {
            return new ShortlistPage(List.of(), 0L);
        }

        String selectSql = """
                SELECT sl.id AS shortlist_id,
                       cust.id AS customer_profile_id,
                       cust.display_id AS customer_display_id,
                       cust.candidate_first_name AS customer_name,
                       cand.id AS candidate_profile_id,
                       cand.display_id AS candidate_display_id,
                       cand.candidate_first_name AS candidate_name,
                       cand.candidate_age AS candidate_age,
                       cp.district AS candidate_district,
                       cp.maslak AS candidate_maslak,
                       cand.education AS candidate_education,
                       cc.id AS crm_case_id,
                       cc.business_id AS crm_case_business_id,
                       sl.status AS status,
                       sl.match_score AS match_score,
                       sl.why_this_match AS why_this_match,
                       sl.note AS note,
                       sl.added_by_name AS added_by_name,
                       sl.created_at AS created_at,
                       sl.updated_at AS updated_at,
                       rec.id AS recommendation_id,
                       rec.share_count AS share_count,
                       coalesce(mip.mutual_state, 'NO_INTEREST') AS mutual_state
                """ + fromAndWhere + """
                ORDER BY sl.updated_at DESC
                LIMIT :limit OFFSET :offset
                """;

        List<ShortlistRow> rows = jdbc.query(selectSql, params, (rs, rowNum) -> new ShortlistRow(
                getUuid(rs, "shortlist_id"),
                getUuid(rs, "customer_profile_id"),
                rs.getString("customer_display_id"),
                rs.getString("customer_name"),
                getUuid(rs, "candidate_profile_id"),
                rs.getString("candidate_display_id"),
                rs.getString("candidate_name"),
                getInteger(rs, "candidate_age"),
                rs.getString("candidate_district"),
                rs.getString("candidate_maslak"),
                rs.getString("candidate_education"),
                getUuid(rs, "crm_case_id"),
                rs.getString("crm_case_business_id"),
                rs.getString("status"),
                getInteger(rs, "match_score"),
                rs.getString("why_this_match"),
                rs.getString("note"),
                rs.getString("added_by_name"),
                getInstant(rs, "created_at"),
                getInstant(rs, "updated_at"),
                getUuid(rs, "recommendation_id"),
                getInteger(rs, "share_count"),
                rs.getString("mutual_state")
        ));
        return new ShortlistPage(rows, total);
    }

    private static String clean(String value) {
        return value != null && !value.isBlank() ? value.trim() : null;
    }

    private static UUID getUuid(ResultSet rs, String col) throws SQLException {
        Object val = rs.getObject(col);
        if (val == null) return null;
        return val instanceof UUID u ? u : UUID.fromString(val.toString());
    }

    private static Integer getInteger(ResultSet rs, String col) throws SQLException {
        Number n = (Number) rs.getObject(col);
        return n != null ? n.intValue() : null;
    }

    private static Instant getInstant(ResultSet rs, String col) throws SQLException {
        OffsetDateTime odt = rs.getObject(col, OffsetDateTime.class);
        return odt != null ? odt.toInstant() : null;
    }
}
