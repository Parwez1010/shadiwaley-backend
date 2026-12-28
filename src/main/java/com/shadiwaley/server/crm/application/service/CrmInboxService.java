package com.shadiwaley.server.crm.application.service;

import com.shadiwaley.server.rishtapipeline.application.service.RishtaPipelinePermissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class CrmInboxService {
    private final NamedParameterJdbcTemplate jdbc;
    private final RishtaPipelinePermissionService permissions;

    public record Notice(UUID id, String category, Instant createdAt, boolean read,
                         boolean pending, UUID proposalId, UUID caseId) {}
    public record Inbox(List<Notice> items, long unread, int page, boolean hasNext) {}

    @Scheduled(fixedDelayString = "${app.crm.inbox.poll-delay-ms:60000}", initialDelayString = "${app.crm.inbox.poll-delay-ms:60000}")
    public void deliverOutstanding() {
        jdbc.update("""
                INSERT INTO crm_employee_notification(employee_id, obligation_key, category)
                SELECT DISTINCT employee.id, o.obligation_key, o.category
                FROM crm_pending_notification_obligation o
                JOIN employee_account employee ON employee.id IN (o.employee_id, o.alternate_employee_id)
                WHERE employee.status = 'ACTIVE' AND employee.role IN ('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')
                  AND (o.visible_after IS NULL OR o.visible_after <= now())
                  AND NOT EXISTS (
                      SELECT 1 FROM crm_employee_notification n
                      WHERE n.employee_id = employee.id AND n.obligation_key = o.obligation_key)
                ORDER BY employee.id, o.obligation_key LIMIT 500
                ON CONFLICT (employee_id, obligation_key) DO NOTHING
                """, new MapSqlParameterSource());
    }

    public Inbox list(int requestedPage, int requestedSize) {
        UUID employee = permissions.getCurrentEmployee().getId();
        int page = Math.max(0, requestedPage);
        int size = Math.clamp(requestedSize, 1, 100);
        var params = new MapSqlParameterSource("employee", employee)
                .addValue("limit", size + 1).addValue("offset", (long) page * size);
        jdbc.update("""
                INSERT INTO crm_employee_notification(employee_id, obligation_key, category)
                SELECT DISTINCT :employee, o.obligation_key, o.category
                FROM crm_pending_notification_obligation o
                WHERE :employee IN (o.employee_id, o.alternate_employee_id)
                  AND (o.visible_after IS NULL OR o.visible_after <= now())
                  AND NOT EXISTS (
                      SELECT 1 FROM crm_employee_notification n
                      WHERE n.employee_id = :employee AND n.obligation_key = o.obligation_key)
                ORDER BY o.obligation_key LIMIT 250
                ON CONFLICT (employee_id, obligation_key) DO NOTHING
                """, params);
        List<Notice> rows = jdbc.query("""
                SELECT n.id, n.category, n.created_at, n.read_at,
                       current_work.obligation_key IS NOT NULL AS pending,
                       current_work.proposal_id, current_work.case_id
                FROM crm_employee_notification n
                LEFT JOIN crm_pending_notification_obligation current_work ON current_work.obligation_key = n.obligation_key
                    AND :employee IN (current_work.employee_id, current_work.alternate_employee_id)
                    AND (current_work.visible_after IS NULL OR current_work.visible_after <= now())
                WHERE n.employee_id = :employee
                ORDER BY n.created_at DESC, n.id DESC LIMIT :limit OFFSET :offset
                """, params, (row, index) -> new Notice(row.getObject("id", UUID.class), row.getString("category"),
                row.getObject("created_at", OffsetDateTime.class).toInstant(), row.getObject("read_at") != null,
                row.getBoolean("pending"), row.getObject("proposal_id", UUID.class), row.getObject("case_id", UUID.class)));
        long unread = jdbc.queryForObject("""
                SELECT count(*) FROM crm_employee_notification WHERE employee_id = :employee AND read_at IS NULL
                """, params, Long.class);
        return new Inbox(rows.subList(0, Math.min(size, rows.size())), unread, page, rows.size() > size);
    }

    public void markRead(UUID noticeId) {
        int updated = jdbc.update("""
                UPDATE crm_employee_notification SET read_at = coalesce(read_at, now())
                WHERE employee_id = :employee AND id = :notice
                """, new MapSqlParameterSource("employee", permissions.getCurrentEmployee().getId())
                .addValue("notice", noticeId));
        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found");
        }
    }

    public void markAllRead() {
        jdbc.update("""
                UPDATE crm_employee_notification SET read_at = now() WHERE employee_id = :employee AND read_at IS NULL
                """, new MapSqlParameterSource("employee", permissions.getCurrentEmployee().getId()));
    }
}
