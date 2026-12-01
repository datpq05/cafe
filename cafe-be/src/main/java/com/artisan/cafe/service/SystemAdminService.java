package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.UpdateSettingsRequest;
import com.artisan.cafe.dto.response.AuditLogResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.SettingResponse;
import java.time.LocalDate;
import java.util.List;

public interface SystemAdminService {

    List<SettingResponse> listSettings();

    List<SettingResponse> updateSettings(UpdateSettingsRequest request);

    PageResponse<AuditLogResponse> listAuditLogs(String module, Long employeeId,
                                                 LocalDate from, LocalDate to, int page, int size);
}
