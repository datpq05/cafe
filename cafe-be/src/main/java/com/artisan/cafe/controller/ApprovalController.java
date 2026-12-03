package com.artisan.cafe.controller;

import com.artisan.cafe.dto.request.ApprovalRequest;
import com.artisan.cafe.dto.response.ApprovalResponse;
import com.artisan.cafe.service.ApprovalService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

// Lớp lịch sử được giữ lại, không đăng ký endpoint công khai.
@RequiredArgsConstructor
@Deprecated
public class ApprovalController {

    private final ApprovalService service;

    @PostMapping
    public ApprovalResponse issue(@Valid @RequestBody ApprovalRequest request) {
        return service.issue(request);
    }
}
