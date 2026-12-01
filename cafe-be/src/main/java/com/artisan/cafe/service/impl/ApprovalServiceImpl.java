package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.ApprovalRequest;
import com.artisan.cafe.dto.response.ApprovalResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.mapper.ApprovalMapper;
import com.artisan.cafe.model.ApprovalToken;
import com.artisan.cafe.repository.ApprovalRepository;
import com.artisan.cafe.service.ApprovalService;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApprovalServiceImpl implements ApprovalService {

    private final ApprovalRepository approvals;
    private final ApprovalMapper mapper;
    private final LoginAttempts attempts;
    private final PasswordEncoder encoder;
    private final String dummyHash;

    public ApprovalServiceImpl(ApprovalRepository approvals, ApprovalMapper mapper, LoginAttempts attempts,
                               PasswordEncoder encoder) {
        this.approvals = approvals;
        this.mapper = mapper;
        this.attempts = attempts;
        this.encoder = encoder;
        this.dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    @Override
    // Lỗi PIN là kết quả của lần thử; vẫn commit bộ đếm dù API trả 403/423.
    @Transactional(noRollbackFor = AppException.class)
    public ApprovalResponse issue(ApprovalRequest request) {
        long requester = CurrentUser.employeeId().orElseThrow(() -> new AccessDeniedException("Cần tài khoản nhân viên"));
        String employeeCode = request.getEmployeeCode();
        // Cả mã thật và mã lạ chịu cùng khóa theo mã trước khi tra nhân viên và chạy BCrypt.
        approvals.lockPinAttempts(employeeCode);
        var approver = approvals.lockPin(employeeCode).orElse(null);
        String pin = request.getPin();
        boolean fitsBCrypt = pin.getBytes(StandardCharsets.UTF_8).length <= 72 && pin.indexOf('\0') < 0;
        // Luôn chạy BCrypt, kể cả khi mã nhân viên không tồn tại, PIN quá dài hoặc đang khóa.
        boolean matches = encoder.matches(fitsBCrypt ? pin : "", approver == null ? dummyHash : approver.getHash())
                && fitsBCrypt;
        if (approver != null && approver.isLocked()) {
            throw pinLocked();
        }
        if (approver == null || !matches) {
            // Cùng bộ đếm theo mã cho cả PIN sai và mã chưa tồn tại; đồng bộ trạng thái lên nhân viên thật.
            var failure = attempts.recordPinFailure(employeeCode);
            Long approverId = approver == null ? null : approver.getEmployeeId();
            approvals.savePinAttempts(approverId, failure.getCount(), failure.getLockedUntil());
            if (failure.getLockedUntil() != null) {
                throw pinLocked();
            }
            throw invalid();
        }
        attempts.resetPinFailures(employeeCode);
        approvals.savePinAttempts(approver.getEmployeeId(), 0, null);
        return approvals.issue(approver.getEmployeeId(), requester, request.getPermission(), request.getTarget())
                .map(mapper::toResponse).orElseThrow(ApprovalServiceImpl::invalid);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public long consume(UUID approvalToken, String permission, String target) {
        long requester = CurrentUser.employeeId().orElseThrow(ApprovalServiceImpl::invalid);
        if (approvalToken == null) {
            throw invalid();
        }
        return approvals.consume(approvalToken, requester, permission, target)
                .map(ApprovalToken::getApproverId).orElseThrow(ApprovalServiceImpl::invalid);
    }

    private static AppException invalid() {
        return new AppException(ErrorCode.APPROVAL_INVALID, "Thông tin duyệt không hợp lệ");
    }

    private static AppException pinLocked() {
        return new AppException(ErrorCode.PIN_LOCKED, "PIN đang bị khóa. Vui lòng thử lại sau");
    }
}
