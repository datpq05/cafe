package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.ApprovalRequest;
import com.artisan.cafe.dto.response.ApprovalResponse;
import java.util.UUID;

public interface ApprovalService {

    ApprovalResponse issue(ApprovalRequest request);

    /** Dùng mã trong giao dịch nghiệp vụ, trả id người duyệt để lưu vết. */
    long consume(UUID approvalToken, String permission, String target);
}
