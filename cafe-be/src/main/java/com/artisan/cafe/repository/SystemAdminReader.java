package com.artisan.cafe.repository;

import com.artisan.cafe.dto.response.AuditLogResponse;
import com.artisan.cafe.dto.response.SettingResponse;
import com.artisan.cafe.utils.SettingRegistry;
import com.artisan.cafe.utils.SettingRegistry.SettingSpec;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class SystemAdminReader {

    private final JdbcClient jdbc;
    private final JsonMapper mapper;

    public List<SettingResponse> listSettings() {
        return jdbc.sql("""
                        SELECT key, value::text AS value_json, description, updated_at
                        FROM settings
                        ORDER BY key""")
                .query((rs, rowNum) -> {
                    SettingResponse r = new SettingResponse();
                    String key = rs.getString("key");
                    r.setKey(key);
                    r.setValue(parseJson(rs.getString("value_json")));
                    r.setDescription(rs.getString("description"));
                    r.setUpdatedAt(rs.getObject("updated_at", OffsetDateTime.class));
                    SettingSpec spec = SettingRegistry.specOf(key);
                    r.setType(spec.getType().name());
                    r.setMin(spec.getMin());
                    r.setMax(spec.getMax());
                    return r;
                })
                .list();
    }

    public int updateSetting(String key, String jsonValue) {
        return jdbc.sql("UPDATE settings SET value = CAST(:val AS jsonb) WHERE key = :key")
                .param("val", jsonValue)
                .param("key", key)
                .update();
    }

    public List<AuditLogResponse> listAuditLogs(String module, Long employeeId, LocalDate from,
                                                LocalDate to, int offset, int limit) {
        return jdbc.sql("""
                        SELECT al.id, al.employee_id, e.full_name AS employee_name,
                               al.action, al.module, al.record_id,
                               al.old_value::text AS old_json, al.new_value::text AS new_json,
                               host(al.ip) AS ip, al.device, al.created_at
                        FROM audit_log al
                        LEFT JOIN employees e ON e.id = al.employee_id
                        WHERE (:module::text IS NULL OR al.module = :module)
                          AND (:empId::bigint IS NULL OR al.employee_id = :empId)
                          AND (:fromDate::date IS NULL OR business_date(al.created_at) >= :fromDate)
                          AND (:toDate::date IS NULL OR business_date(al.created_at) <= :toDate)
                        ORDER BY al.created_at DESC, al.id DESC
                        LIMIT :limit OFFSET :offset""")
                .param("module", blankToNull(module), Types.VARCHAR)
                .param("empId", employeeId, Types.BIGINT)
                .param("fromDate", from, Types.DATE)
                .param("toDate", to, Types.DATE)
                .param("limit", limit)
                .param("offset", offset)
                .query((rs, rowNum) -> {
                    AuditLogResponse r = new AuditLogResponse();
                    r.setId(rs.getLong("id"));
                    r.setEmployeeId(rs.getObject("employee_id", Long.class));
                    r.setEmployeeName(rs.getString("employee_name"));
                    r.setAction(rs.getString("action"));
                    r.setModule(rs.getString("module"));
                    r.setRecordId(rs.getString("record_id"));
                    r.setOldValue(parseJson(rs.getString("old_json")));
                    r.setNewValue(parseJson(rs.getString("new_json")));
                    r.setIp(rs.getString("ip"));
                    r.setDevice(rs.getString("device"));
                    r.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
                    return r;
                })
                .list();
    }

    public long countAuditLogs(String module, Long employeeId, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT count(*)
                        FROM audit_log al
                        WHERE (:module::text IS NULL OR al.module = :module)
                          AND (:empId::bigint IS NULL OR al.employee_id = :empId)
                          AND (:fromDate::date IS NULL OR business_date(al.created_at) >= :fromDate)
                          AND (:toDate::date IS NULL OR business_date(al.created_at) <= :toDate)""")
                .param("module", blankToNull(module), Types.VARCHAR)
                .param("empId", employeeId, Types.BIGINT)
                .param("fromDate", from, Types.DATE)
                .param("toDate", to, Types.DATE)
                .query(Long.class)
                .single();
    }

    private Object parseJson(String raw) {
        if (raw == null) {
            return null;
        }
        return mapper.readValue(raw, Object.class);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
