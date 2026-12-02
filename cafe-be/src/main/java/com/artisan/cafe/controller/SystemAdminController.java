package com.artisan.cafe.controller;

import com.artisan.cafe.dto.request.UpdateSettingsRequest;
import com.artisan.cafe.dto.response.AuditLogResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.SettingResponse;
import com.artisan.cafe.service.SystemAdminService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class SystemAdminController {

    private final SystemAdminService service;

    @GetMapping("/settings")
    @Operation(summary = "Lấy cài đặt hệ thống, máy in và định mức kiểm kho")
    public List<SettingResponse> listSettings() {
        return service.listSettings();
    }

    @PutMapping("/settings")
    @Operation(summary = "Cập nhật cài đặt hệ thống, máy in và định mức kiểm kho")
    public List<SettingResponse> updateSettings(@Valid @RequestBody UpdateSettingsRequest request) {
        return service.updateSettings(request);
    }

    @GetMapping("/audit-logs")
    public PageResponse<AuditLogResponse> listAuditLogs(
            @RequestParam(required = false) String module,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.listAuditLogs(module, employeeId, from, to, page, size);
    }
}
