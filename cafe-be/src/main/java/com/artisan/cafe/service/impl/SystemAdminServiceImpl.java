package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.dto.request.UpdateSettingsRequest;
import com.artisan.cafe.dto.response.AuditLogResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.SettingResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.repository.SystemAdminReader;
import com.artisan.cafe.service.SystemAdminService;
import com.artisan.cafe.utils.SettingRegistry;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class SystemAdminServiceImpl implements SystemAdminService {

    private static final long MAX_RANGE_DAYS = 366L;

    private final SystemAdminReader reader;
    private final JsonMapper mapper;

    @Override
    @Transactional(readOnly = true)
    public List<SettingResponse> listSettings() {
        return reader.listSettings();
    }

    @Override
    @Transactional
    public List<SettingResponse> updateSettings(UpdateSettingsRequest request) {
        Map<String, String> serialized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : request.getSettings().entrySet()) {
            serialized.put(entry.getKey(), SettingRegistry.validateAndSerialize(
                    entry.getKey(), entry.getValue(), mapper));
        }
        for (Map.Entry<String, String> entry : serialized.entrySet()) {
            int updated = reader.updateSetting(entry.getKey(), entry.getValue());
            if (updated == 0) {
                throw new AppException(ErrorCode.INVALID_INPUT,
                        "Không tồn tại khóa cài đặt: " + entry.getKey());
            }
        }
        return reader.listSettings();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> listAuditLogs(String module, Long employeeId,
                                                        LocalDate from, LocalDate to, int page, int size) {
        if (from != null && to != null) {
            if (from.isAfter(to)) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Ngày bắt đầu không được sau ngày kết thúc");
            }
            if (ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Khoảng ngày không được vượt quá 366 ngày");
            }
        }
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<AuditLogResponse> items = reader.listAuditLogs(
                module, employeeId, from, to, safePage * safeSize, safeSize);
        long total = reader.countAuditLogs(module, employeeId, from, to);
        return new PageResponse<>(items, safePage, safeSize, total);
    }
}
