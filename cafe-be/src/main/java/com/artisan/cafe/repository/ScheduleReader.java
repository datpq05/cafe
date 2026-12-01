package com.artisan.cafe.repository;

import com.artisan.cafe.dto.response.LeaveRequestResponse;
import com.artisan.cafe.dto.response.ShiftAssignmentResponse;
import com.artisan.cafe.dto.response.ShiftTemplateResponse;
import com.artisan.cafe.dto.response.SwapRequestResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class ScheduleReader {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public List<ShiftTemplateResponse> listTemplates() {
        return jdbc.sql("SELECT id, code, name, start_time, end_time, min_staff FROM shift_templates ORDER BY start_time, code")
                .query(this::mapTemplate).list();
    }

    public Optional<ShiftTemplateResponse> findTemplateById(long id) {
        return jdbc.sql("SELECT id, code, name, start_time, end_time, min_staff FROM shift_templates WHERE id = :id")
                .param("id", id).query(this::mapTemplate).optional();
    }

    public Optional<ShiftTemplateResponse> findTemplateByCode(String code) {
        return jdbc.sql("SELECT id, code, name, start_time, end_time, min_staff FROM shift_templates WHERE code = :code")
                .param("code", code).query(this::mapTemplate).optional();
    }

    public ShiftTemplateResponse insertTemplate(String code, String name, LocalTime startTime, LocalTime endTime,
                                                Map<String, Integer> minStaff) {
        long id = jdbc.sql("""
                        INSERT INTO shift_templates (code, name, start_time, end_time, min_staff)
                        VALUES (:code, :name, CAST(:startTime AS time), CAST(:endTime AS time), CAST(:minStaff AS jsonb))
                        RETURNING id""")
                .param("code", code)
                .param("name", name)
                .param("startTime", startTime.toString())
                .param("endTime", endTime.toString())
                .param("minStaff", json.writeValueAsString(minStaff))
                .query(Long.class).single();
        return findTemplateById(id).orElseThrow();
    }

    public ShiftTemplateResponse updateTemplate(long id, String code, String name, LocalTime startTime, LocalTime endTime,
                                                Map<String, Integer> minStaff) {
        jdbc.sql("""
                        UPDATE shift_templates
                        SET code = :code, name = :name, start_time = CAST(:startTime AS time),
                            end_time = CAST(:endTime AS time), min_staff = CAST(:minStaff AS jsonb)
                        WHERE id = :id""")
                .param("id", id)
                .param("code", code)
                .param("name", name)
                .param("startTime", startTime.toString())
                .param("endTime", endTime.toString())
                .param("minStaff", json.writeValueAsString(minStaff))
                .update();
        return findTemplateById(id).orElseThrow();
    }

    public int deleteTemplate(long id) {
        return jdbc.sql("DELETE FROM shift_templates WHERE id = :id").param("id", id).update();
    }

    private ShiftTemplateResponse mapTemplate(ResultSet rs, int rowNum) throws SQLException {
        ShiftTemplateResponse r = new ShiftTemplateResponse();
        r.setId(rs.getLong("id"));
        r.setCode(rs.getString("code"));
        r.setName(rs.getString("name"));
        r.setStartTime(LocalTime.parse(rs.getString("start_time")));
        r.setEndTime(LocalTime.parse(rs.getString("end_time")));
        String rawMin = rs.getString("min_staff");
        Map<String, Integer> minStaff = rawMin == null || rawMin.isBlank()
                ? new LinkedHashMap<>()
                : json.readValue(rawMin, new TypeReference<Map<String, Integer>>() {});
        r.setMinStaff(minStaff);
        return r;
    }

    public long assignShift(long employeeId, LocalDate workDate, String templateCode) {
        return jdbc.sql("SELECT assign_shift(:empId, :workDate, :templateCode)")
                .param("empId", employeeId)
                .param("workDate", workDate)
                .param("templateCode", templateCode)
                .query(Long.class).single();
    }

    public List<ShiftAssignmentResponse> weekAssignments(LocalDate from, LocalDate to, Long employeeId, boolean publishedOnly) {
        StringBuilder sql = new StringBuilder("""
                SELECT sa.id, sa.employee_id, e.code AS employee_code, e.full_name AS employee_name, e.position,
                       sa.template_id, st.code AS template_code, st.name AS template_name,
                       sa.work_date, sa.starts_at, sa.ends_at, sa.status
                FROM shift_assignments sa
                JOIN employees e ON e.id = sa.employee_id
                LEFT JOIN shift_templates st ON st.id = sa.template_id
                WHERE sa.work_date BETWEEN :from AND :to
                  AND sa.status <> 'CANCELLED'
                """);
        if (employeeId != null) {
            sql.append(" AND sa.employee_id = :empId");
        }
        if (publishedOnly) {
            sql.append(" AND sa.status = 'PUBLISHED'");
        }
        sql.append(" ORDER BY sa.work_date, sa.starts_at, e.code");

        var spec = jdbc.sql(sql.toString())
                .param("from", from)
                .param("to", to);
        if (employeeId != null) {
            spec = spec.param("empId", employeeId);
        }
        return spec.query(ScheduleReader::mapAssignment).list();
    }

    public boolean hasOverlappingShift(long employeeId, OffsetDateTime startsAt, OffsetDateTime endsAt, Long excludeAssignmentId) {
        return jdbc.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM shift_assignments
                            WHERE employee_id = :empId
                              AND status <> 'CANCELLED'
                              AND (:excludeId::bigint IS NULL OR id <> :excludeId)
                              AND tstzrange(starts_at, ends_at) && tstzrange(:startsAt, :endsAt)
                        )""")
                .param("empId", employeeId)
                .param("excludeId", excludeAssignmentId)
                .param("startsAt", startsAt)
                .param("endsAt", endsAt)
                .query(Boolean.class).single();
    }

    public boolean hasApprovedLeave(long employeeId, LocalDate workDate) {
        return jdbc.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM leave_requests
                            WHERE employee_id = :empId
                              AND status = 'APPROVED'
                              AND :workDate BETWEEN from_date AND to_date
                        )""")
                .param("empId", employeeId)
                .param("workDate", workDate)
                .query(Boolean.class).single();
    }

    public int publishWeek(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        UPDATE shift_assignments
                        SET status = 'PUBLISHED'
                        WHERE status = 'DRAFT' AND work_date BETWEEN :from AND :to""")
                .param("from", from)
                .param("to", to)
                .update();
    }

    public List<SwapRequestResponse> listSwaps(String status, Long employeeId) {
        StringBuilder sql = new StringBuilder("""
                SELECT sr.id, sr.assignment_id, sa.work_date, st.code AS template_code,
                       sa.starts_at, sa.ends_at,
                       sr.requested_by, req.full_name AS requested_by_name,
                       sr.swap_with, sw.full_name AS swap_with_name,
                       sr.status, sr.decided_by, sr.created_at
                FROM shift_swap_requests sr
                JOIN shift_assignments sa ON sa.id = sr.assignment_id
                LEFT JOIN shift_templates st ON st.id = sa.template_id
                JOIN employees req ON req.id = sr.requested_by
                JOIN employees sw ON sw.id = sr.swap_with
                WHERE 1=1
                """);
        if (status != null && !status.isBlank()) {
            sql.append(" AND sr.status = :status");
        }
        if (employeeId != null) {
            sql.append(" AND (sr.requested_by = :empId OR sr.swap_with = :empId)");
        }
        sql.append(" ORDER BY sr.created_at DESC, sr.id DESC");
        var spec = jdbc.sql(sql.toString());
        if (status != null && !status.isBlank()) {
            spec = spec.param("status", status);
        }
        if (employeeId != null) {
            spec = spec.param("empId", employeeId);
        }
        return spec.query(ScheduleReader::mapSwap).list();
    }

    public List<LeaveRequestResponse> listLeaves(String status, Long employeeId) {
        StringBuilder sql = new StringBuilder("""
                SELECT lr.id, lr.employee_id, e.code AS employee_code, e.full_name AS employee_name,
                       lr.from_date, lr.to_date, lr.kind, lr.reason, lr.status, lr.decided_by, lr.created_at
                FROM leave_requests lr
                JOIN employees e ON e.id = lr.employee_id
                WHERE 1=1
                """);
        if (status != null && !status.isBlank()) {
            sql.append(" AND lr.status = :status");
        }
        if (employeeId != null) {
            sql.append(" AND lr.employee_id = :empId");
        }
        sql.append(" ORDER BY lr.created_at DESC, lr.id DESC");
        var spec = jdbc.sql(sql.toString());
        if (status != null && !status.isBlank()) {
            spec = spec.param("status", status);
        }
        if (employeeId != null) {
            spec = spec.param("empId", employeeId);
        }
        return spec.query(ScheduleReader::mapLeave).list();
    }

    private static ShiftAssignmentResponse mapAssignment(ResultSet rs, int rowNum) throws SQLException {
        ShiftAssignmentResponse r = new ShiftAssignmentResponse();
        r.setId(rs.getLong("id"));
        r.setEmployeeId(rs.getLong("employee_id"));
        r.setEmployeeCode(rs.getString("employee_code"));
        r.setEmployeeName(rs.getString("employee_name"));
        r.setPosition(rs.getString("position"));
        r.setTemplateId(rs.getObject("template_id", Long.class));
        r.setTemplateCode(rs.getString("template_code"));
        r.setTemplateName(rs.getString("template_name"));
        r.setWorkDate(rs.getObject("work_date", LocalDate.class));
        r.setStartsAt(rs.getObject("starts_at", OffsetDateTime.class));
        r.setEndsAt(rs.getObject("ends_at", OffsetDateTime.class));
        r.setStatus(rs.getString("status"));
        return r;
    }

    private static SwapRequestResponse mapSwap(ResultSet rs, int rowNum) throws SQLException {
        SwapRequestResponse r = new SwapRequestResponse();
        r.setId(rs.getLong("id"));
        r.setAssignmentId(rs.getLong("assignment_id"));
        r.setWorkDate(rs.getObject("work_date", LocalDate.class));
        r.setTemplateCode(rs.getString("template_code"));
        r.setStartsAt(rs.getObject("starts_at", OffsetDateTime.class));
        r.setEndsAt(rs.getObject("ends_at", OffsetDateTime.class));
        r.setRequestedBy(rs.getLong("requested_by"));
        r.setRequestedByName(rs.getString("requested_by_name"));
        r.setSwapWith(rs.getLong("swap_with"));
        r.setSwapWithName(rs.getString("swap_with_name"));
        r.setStatus(rs.getString("status"));
        r.setDecidedBy(rs.getObject("decided_by", Long.class));
        r.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
        return r;
    }

    private static LeaveRequestResponse mapLeave(ResultSet rs, int rowNum) throws SQLException {
        LeaveRequestResponse r = new LeaveRequestResponse();
        r.setId(rs.getLong("id"));
        r.setEmployeeId(rs.getLong("employee_id"));
        r.setEmployeeCode(rs.getString("employee_code"));
        r.setEmployeeName(rs.getString("employee_name"));
        r.setFromDate(rs.getObject("from_date", LocalDate.class));
        r.setToDate(rs.getObject("to_date", LocalDate.class));
        r.setKind(rs.getString("kind"));
        r.setReason(rs.getString("reason"));
        r.setStatus(rs.getString("status"));
        r.setDecidedBy(rs.getObject("decided_by", Long.class));
        r.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
        return r;
    }
}
