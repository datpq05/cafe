package com.artisan.cafe.repository;

import com.artisan.cafe.dto.response.AttendanceResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class AttendanceReader {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public List<String> allowedIps() {
        return jdbc.sql("SELECT value::text FROM settings WHERE key = 'attendance.allowed_ips'")
                .query(String.class).optional()
                .map(raw -> {
                    List<String> list = json.readValue(raw, new TypeReference<List<String>>() {});
                    return list == null ? List.<String>of() : list;
                })
                .orElse(List.of());
    }

    public Optional<MatchedShift> findNearestShift(long employeeId, OffsetDateTime now, int earlyMinutes) {
        return jdbc.sql("""
                        SELECT sa.id, sa.work_date, sa.starts_at, sa.ends_at
                        FROM shift_assignments sa
                        WHERE sa.employee_id = :empId
                          AND sa.status = 'PUBLISHED'
                          AND NOT EXISTS (SELECT 1 FROM attendances a WHERE a.assignment_id = sa.id)
                          AND :now >= sa.starts_at - make_interval(mins => :earlyMinutes)
                          AND :now < sa.ends_at
                        ORDER BY abs(extract(epoch FROM (:now - sa.starts_at))) ASC
                        LIMIT 1""")
                .param("empId", employeeId)
                .param("now", now)
                .param("earlyMinutes", earlyMinutes)
                .query((rs, i) -> new MatchedShift(
                        rs.getLong("id"),
                        rs.getObject("work_date", LocalDate.class),
                        rs.getObject("starts_at", OffsetDateTime.class),
                        rs.getObject("ends_at", OffsetDateTime.class)))
                .optional();
    }

    public long insertCheckIn(long employeeId, Long assignmentId, LocalDate workDate, OffsetDateTime checkIn,
                              String method, boolean outsideShift, String ip) {
        return jdbc.sql("""
                        INSERT INTO attendances (employee_id, assignment_id, work_date, check_in, method, outside_shift, ip)
                        VALUES (:empId, :assignmentId, :workDate, :checkIn, :method, :outsideShift, nullif(:ip, '')::inet)
                        RETURNING id""")
                .param("empId", employeeId)
                .param("assignmentId", assignmentId)
                .param("workDate", workDate)
                .param("checkIn", checkIn)
                .param("method", method)
                .param("outsideShift", outsideShift)
                .param("ip", ip == null ? "" : ip)
                .query(Long.class).single();
    }

    public Optional<AttendanceResponse> findById(long id) {
        return jdbc.sql(BASE_SELECT + " WHERE a.id = :id")
                .param("id", id)
                .query(AttendanceReader::mapRow)
                .optional();
    }

    public List<AttendanceResponse> findByDate(LocalDate date) {
        return jdbc.sql(BASE_SELECT + " WHERE a.work_date = :date ORDER BY e.code, a.check_in")
                .param("date", date)
                .query(AttendanceReader::mapRow)
                .list();
    }

    public List<AttendanceResponse> findByEmployee(long employeeId, LocalDate from, LocalDate to) {
        StringBuilder sql = new StringBuilder(BASE_SELECT).append(" WHERE a.employee_id = :empId");
        if (from != null) {
            sql.append(" AND a.work_date >= :from");
        }
        if (to != null) {
            sql.append(" AND a.work_date <= :to");
        }
        sql.append(" ORDER BY a.check_in DESC, a.id DESC");
        var spec = jdbc.sql(sql.toString()).param("empId", employeeId);
        if (from != null) {
            spec = spec.param("from", from);
        }
        if (to != null) {
            spec = spec.param("to", to);
        }
        return spec.query(AttendanceReader::mapRow).list();
    }

    private static final String BASE_SELECT = """
            SELECT a.id, a.employee_id, e.code AS employee_code, e.full_name AS employee_name,
                   a.assignment_id, st.code AS template_code, sa.starts_at AS shift_starts_at, sa.ends_at AS shift_ends_at,
                   a.work_date, a.check_in, a.check_out, a.worked_minutes, a.missing_minutes,
                   a.overtime_minutes, a.overtime_approved_by, a.method, a.edit_reason,
                   a.outside_shift, host(a.ip) AS ip, a.status, a.approved_by, a.created_at
            FROM attendances a
            JOIN employees e ON e.id = a.employee_id
            LEFT JOIN shift_assignments sa ON sa.id = a.assignment_id
            LEFT JOIN shift_templates st ON st.id = sa.template_id
            """;

    private static AttendanceResponse mapRow(ResultSet rs, int rowNum) throws SQLException {
        AttendanceResponse r = new AttendanceResponse();
        r.setId(rs.getLong("id"));
        r.setEmployeeId(rs.getLong("employee_id"));
        r.setEmployeeCode(rs.getString("employee_code"));
        r.setEmployeeName(rs.getString("employee_name"));
        r.setAssignmentId(rs.getObject("assignment_id", Long.class));
        r.setTemplateCode(rs.getString("template_code"));
        r.setShiftStartsAt(rs.getObject("shift_starts_at", OffsetDateTime.class));
        r.setShiftEndsAt(rs.getObject("shift_ends_at", OffsetDateTime.class));
        r.setWorkDate(rs.getObject("work_date", LocalDate.class));
        r.setCheckIn(rs.getObject("check_in", OffsetDateTime.class));
        r.setCheckOut(rs.getObject("check_out", OffsetDateTime.class));
        r.setWorkedMinutes(rs.getObject("worked_minutes", Integer.class));
        r.setMissingMinutes(rs.getInt("missing_minutes"));
        r.setOvertimeMinutes(rs.getInt("overtime_minutes"));
        r.setOvertimeApprovedBy(rs.getObject("overtime_approved_by", Long.class));
        r.setMethod(rs.getString("method"));
        r.setEditReason(rs.getString("edit_reason"));
        r.setOutsideShift(rs.getBoolean("outside_shift"));
        r.setIp(rs.getString("ip"));
        r.setStatus(rs.getString("status"));
        r.setApprovedBy(rs.getObject("approved_by", Long.class));
        r.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
        return r;
    }

    public static final class MatchedShift {
        private final long id;
        private final LocalDate workDate;
        private final OffsetDateTime startsAt;
        private final OffsetDateTime endsAt;

        public MatchedShift(long id, LocalDate workDate, OffsetDateTime startsAt, OffsetDateTime endsAt) {
            this.id = id;
            this.workDate = workDate;
            this.startsAt = startsAt;
            this.endsAt = endsAt;
        }

        public long id() {
            return id;
        }

        public LocalDate workDate() {
            return workDate;
        }

        public OffsetDateTime startsAt() {
            return startsAt;
        }

        public OffsetDateTime endsAt() {
            return endsAt;
        }
    }
}
