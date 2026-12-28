package com.shadiwaley.server.crm.application.service;

import com.shadiwaley.server.employee.domain.EmployeeRole;
import com.shadiwaley.server.rishtapipeline.application.service.RishtaPipelinePermissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class CrmOperationsService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");
    private static final String QUEUE = """
            WITH queue AS (
                SELECT q.*, review.reviewed_by, review.reviewed_at,
                       CASE
                           WHEN follow_up_status = 'COMPLETED' OR review.reviewed_at IS NOT NULL THEN 'COMPLETED'
                           WHEN category IN ('UPCOMING_MEETING', 'UPCOMING_ENGAGEMENT') THEN 'UPCOMING'
                           WHEN due_at < :now THEN 'OVERDUE'
                           WHEN due_at >= :tomorrow THEN 'UPCOMING'
                           ELSE 'TODAY'
                       END AS bucket
                FROM crm_operations_work q
                LEFT JOIN crm_current_cancellation cancellation
                    ON q.category = 'CLOSURE_REVIEW' AND cancellation.proposal_id = q.proposal_id
                LEFT JOIN crm_cancellation_review review ON review.proposal_id = cancellation.proposal_id
                    AND review.cancellation_reference = cancellation.cancellation_reference
                WHERE (CAST(:employee AS uuid) IS NULL OR q.employee_id = :employee OR q.alternate_employee_id = :employee
                       OR (:allowUnassignedClaim AND q.category = 'UNASSIGNED_RISHTA'))
                  AND (category NOT IN ('UPCOMING_MEETING', 'UPCOMING_ENGAGEMENT')
                       OR due_at >= :now AND due_at < :horizon)
            )
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final RishtaPipelinePermissionService permissions;

    public enum Bucket { OVERDUE, TODAY, UPCOMING, COMPLETED, OPEN }
    public enum QueueSort { DUE, PRIORITY, RECENT }
    public enum Channel { CRM_ASSISTED, SELF_SERVICE, MIXED, UNKNOWN }

    public record QueueFilter(Integer page, Integer size, Bucket bucket, String category, String search,
                              String priority, QueueSort sort, UUID employeeId,
                              @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueFrom,
                              @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueThrough,
                              String workGroup) {}
    public record WorkGroupCount(String key, String label, long count) {}
    public record QueuePage(List<WorkItem> items, int page, int size, long total, String timezone,
                            List<WorkGroupCount> groups) {
        public QueuePage(List<WorkItem> items, int page, int size, long total, String timezone) {
            this(items, page, size, total, timezone, List.of());
        }
    }
    public record WorkItem(UUID id, String businessId, String category, String summary, String stage, String action,
                           String priority, Instant dueAt, String employee, String source, UUID caseId,
                           UUID proposalId, String proposalBusinessId, UUID profileId, UUID familyId, String bucket,
                           String channel, String outcome, String reviewerName, Instant reviewedAt,
                           String workGroup, String workGroupLabel) {
        public WorkItem(UUID id, String businessId, String category, String summary, String stage, String action,
                        String priority, Instant dueAt, String employee, String source, UUID caseId,
                        UUID proposalId, String proposalBusinessId, UUID profileId, UUID familyId, String bucket,
                        String channel, String outcome, String reviewerName, Instant reviewedAt) {
            this(id, businessId, category, summary, stage, action, priority, dueAt, employee, source, caseId,
                    proposalId, proposalBusinessId, profileId, familyId, bucket, channel, outcome, reviewerName,
                    reviewedAt, null, null);
        }
    }
    public record AnalyticsFilter(
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            String district, String state, UUID employeeId, Channel channel, String outcome, String stage) {}
    public record Metric(String key, long count) {}
    public record FunnelMetric(String key, long count, Long cohortSize, BigDecimal conversionPercent) {}
    public record Analytics(List<Metric> metrics, List<FunnelMetric> funnel, String timezone) {}

    public QueuePage queue(QueueFilter filter) {
        if (filter.dueFrom() != null && filter.dueThrough() != null && filter.dueFrom().isAfter(filter.dueThrough())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid due date range");
        }
        int page = filter.page() == null ? 0 : Math.max(0, filter.page());
        int size = filter.size() == null ? 20 : Math.clamp(filter.size(), 1, 100);
        Bucket bucket = filter.bucket() == null ? Bucket.OPEN : filter.bucket();
        String term = clean(filter.search());
        MapSqlParameterSource params = parameters(filter.employeeId())
                .addValue("category", filter.category()).addValue("priority", filter.priority())
                .addValue("workGroup", clean(filter.workGroup()))
                .addValue("bucket", bucket.name()).addValue("term", term)
                .addValue("dueFrom", start(filter.dueFrom()))
                .addValue("dueTo", filter.dueThrough() == null ? null : start(filter.dueThrough().plusDays(1)))
                .addValue("limit", size).addValue("offset", (long) page * size);
        String baseWhere = """
                WHERE (CAST(:category AS text) IS NULL OR q.category = :category)
                  AND (CAST(:priority AS text) IS NULL OR q.priority = :priority)
                  AND (q.bucket = :bucket OR :bucket = 'OPEN' AND q.bucket <> 'COMPLETED')
                  AND (CAST(:dueFrom AS timestamptz) IS NULL OR q.due_at >= :dueFrom)
                  AND (CAST(:dueTo AS timestamptz) IS NULL OR q.due_at < :dueTo)
                """;
        if (term != null) {
            baseWhere += term.matches("(?i)QBL-[A-Z]+-[0-9]{6,}")
                    ? " AND (q.business_id = upper(:term) OR q.proposal_business_id = upper(:term))"
                    : " AND strpos(lower(concat_ws(' ', q.business_id, q.proposal_business_id, q.summary)), lower(:term)) > 0";
        }
        String where = baseWhere + " AND (CAST(:workGroup AS text) IS NULL OR q.work_group = :workGroup) ";
        long total = jdbc.queryForObject(QUEUE + "SELECT count(*) FROM queue q " + where, params, Long.class);
        List<WorkGroupCount> groups = jdbc.query(QUEUE + """
                , filtered AS (SELECT q.id, q.work_group FROM queue q
                """ + baseWhere + """
                )
                SELECT wg.work_group, wg.work_group_label, count(filtered.id) AS cnt
                FROM crm_operations_work_group wg
                LEFT JOIN filtered ON filtered.work_group = wg.work_group
                GROUP BY wg.work_group, wg.work_group_label, wg.sort_order
                ORDER BY wg.sort_order
                """, params, (row, idx) -> new WorkGroupCount(
                row.getString("work_group"),
                row.getString("work_group_label"),
                row.getLong("cnt")));
        String priority = "CASE priority WHEN 'URGENT' THEN 0 WHEN 'HIGH' THEN 1 WHEN 'MEDIUM' THEN 2 ELSE 3 END";
        String sort = switch (filter.sort() == null ? QueueSort.DUE : filter.sort()) {
            case PRIORITY -> priority + ", due_at ASC NULLS LAST";
            case RECENT -> "due_at DESC NULLS LAST";
            case DUE -> "due_at ASC NULLS LAST, " + priority;
        };
        List<WorkItem> items = jdbc.query(QUEUE + """
                SELECT q.*, primary_owner.full_name AS employee_name, secondary_owner.full_name AS alternate_name,
                       f.channel AS follow_up_channel, f.outcome AS follow_up_outcome, profile.user_account_id AS family_id,
                       reviewer.full_name AS reviewer_name
                FROM queue q
                LEFT JOIN employee_account primary_owner ON primary_owner.id = q.employee_id
                LEFT JOIN employee_account secondary_owner ON secondary_owner.id = q.alternate_employee_id
                LEFT JOIN employee_account reviewer ON reviewer.id = q.reviewed_by
                LEFT JOIN crm_follow_up f ON f.id = q.id AND q.category = 'FOLLOW_UP'
                LEFT JOIN user_profile profile ON profile.id = q.profile_id
                """ + where + " ORDER BY " + sort + ", category, q.id LIMIT :limit OFFSET :offset",
                params, (row, index) -> mapWork(row, (UUID) params.getValue("employee")));
        return new QueuePage(items, page, size, total, BUSINESS_ZONE.getId(), groups);
    }

    private static WorkItem mapWork(ResultSet row, UUID employee) throws SQLException {
        OffsetDateTime due = row.getObject("due_at", OffsetDateTime.class);
        OffsetDateTime reviewedAt = row.getObject("reviewed_at", OffsetDateTime.class);
        String category = row.getString("category");
        String stage = "CLOSURE_REVIEW".equals(category)
                ? (reviewedAt == null ? "REVIEW_PENDING" : "REVIEWED") : row.getString("stage");
        String owner = row.getString("employee_name");
        if (owner == null || employee != null && employee.equals(row.getObject("alternate_employee_id", UUID.class))) {
            owner = row.getString("alternate_name");
        }
        return new WorkItem(row.getObject("id", UUID.class), row.getString("business_id"),
                category, row.getString("summary"), stage,
                row.getString("action").replaceFirst("^\\[REC:[0-9a-fA-F-]+] ", ""),
                row.getString("priority"), due == null ? null : due.toInstant(),
                owner, row.getString("source"), row.getObject("case_id", UUID.class),
                row.getObject("proposal_id", UUID.class), row.getString("proposal_business_id"),
                row.getObject("profile_id", UUID.class), row.getObject("family_id", UUID.class), row.getString("bucket"),
                row.getString("follow_up_channel"), row.getString("follow_up_outcome"),
                row.getString("reviewer_name"), reviewedAt == null ? null : reviewedAt.toInstant(),
                row.getString("work_group"), row.getString("work_group_label"));
    }

    public Analytics analytics(AnalyticsFilter filter) {
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "From date must be on or before to date");
        }
        MapSqlParameterSource params = parameters(filter.employeeId())
                .addValue("from", start(filter.from()))
                .addValue("to", filter.to() == null ? null : start(filter.to().plusDays(1)))
                .addValue("district", clean(filter.district())).addValue("state", clean(filter.state()))
                .addValue("channel", filter.channel() == null ? null : filter.channel().name())
                .addValue("outcome", clean(filter.outcome())).addValue("stage", clean(filter.stage()));
        List<Metric> metrics = jdbc.query(CrmOperationsAnalytics.DASHBOARD, params,
                (row, index) -> new Metric(row.getString(1), row.getLong(2)));
        List<FunnelMetric> funnel = jdbc.query(CrmOperationsAnalytics.FUNNEL, params,
                (row, index) -> new FunnelMetric(row.getString(1), row.getLong(2),
                        row.getObject(3, Long.class), row.getBigDecimal(4)));
        return new Analytics(metrics, funnel, BUSINESS_ZONE.getId());
    }

    private MapSqlParameterSource parameters(UUID requestedEmployee) {
        var employee = permissions.getCurrentEmployee();
        Instant now = Instant.now();
        LocalDate today = now.atZone(BUSINESS_ZONE).toLocalDate();
        boolean portfolioWide = permissions.isPortfolioWideViewer(employee);
        return new MapSqlParameterSource("employee", portfolioWide ? requestedEmployee : employee.getId())
                .addValue("allowUnassignedClaim", employee.getRole() == EmployeeRole.CRM_AGENT)
                .addValue("now", now.atOffset(ZoneOffset.UTC))
                .addValue("tomorrow", start(today.plusDays(1)))
                .addValue("horizon", start(today.plusDays(15)));
    }

    private static OffsetDateTime start(LocalDate date) {
        return date == null ? null : date.atStartOfDay(BUSINESS_ZONE).toOffsetDateTime();
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
