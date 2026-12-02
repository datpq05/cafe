package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.AdvanceRequestStatus;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.ApproveAdvanceRequest;
import com.artisan.cafe.dto.request.CreateAdvanceRequest;
import com.artisan.cafe.dto.request.RejectAdvanceRequest;
import com.artisan.cafe.dto.request.SubmitAdvanceRequest;
import com.artisan.cafe.dto.response.AdvanceRequestResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.AdvanceRequestMapper;
import com.artisan.cafe.model.AdvanceRequest;
import com.artisan.cafe.repository.AdvanceRequestRepository;
import com.artisan.cafe.repository.SettingReader;
import com.artisan.cafe.service.AdvanceRequestService;
import com.artisan.cafe.service.PayrollService;
import java.time.OffsetDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdvanceRequestServiceImpl implements AdvanceRequestService {

    private final AdvanceRequestRepository requests;
    private final AdvanceRequestMapper mapper;
    private final PayrollService payroll;
    private final SettingReader settings;

    @Override
    @Transactional
    public AdvanceRequestResponse submit(SubmitAdvanceRequest request) {
        long employeeId = CurrentUser.staffId();
        checkLimit(request.getAmount());
        AdvanceRequest saved = new AdvanceRequest();
        saved.setEmployeeId(employeeId);
        saved.setAmount(request.getAmount());
        saved.setReason(request.getReason().trim());
        saved.setCreatedAt(OffsetDateTime.now());
        return mapper.toResponse(requests.saveAndFlush(saved));
    }

    @Override
    public PageResponse<AdvanceRequestResponse> listMine(int page, int size) {
        return toPage(requests.findByEmployeeId(CurrentUser.staffId(), pagination(page, size)));
    }

    @Override
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    public PageResponse<AdvanceRequestResponse> list(AdvanceRequestStatus status, int page, int size) {
        PageRequest pagination = pagination(page, size);
        return toPage(status == null ? requests.findAll(pagination) : requests.findByStatus(status, pagination));
    }

    @Override
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    public void requireDecisionAccess() {
        // Kiểm quyền trước khi đọc kết quả theo Idempotency-Key.
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    public AdvanceRequestResponse approve(long id, ApproveAdvanceRequest request) {
        AdvanceRequest pending = findPending(id);
        checkLimit(pending.getAmount());
        CreateAdvanceRequest advance = new CreateAdvanceRequest();
        advance.setFund(request.getFund());
        advance.setCashShiftId(request.getCashShiftId());
        advance.setRegister(request.getRegister());
        advance.setAmount(pending.getAmount());
        advance.setNote("Duyệt yêu cầu tạm ứng #" + id);
        pending.setCashTransactionId(payroll.createAdvance(pending.getEmployeeId(), advance).getId());
        return finish(pending, AdvanceRequestStatus.APPROVED);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    public AdvanceRequestResponse reject(long id, RejectAdvanceRequest request) {
        AdvanceRequest pending = findPending(id);
        pending.setRejectionReason(request.getReason().trim());
        return finish(pending, AdvanceRequestStatus.REJECTED);
    }

    private AdvanceRequest findPending(long id) {
        AdvanceRequest request = requests.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy yêu cầu tạm ứng"));
        if (request.getStatus() != AdvanceRequestStatus.PENDING) {
            throw new AppException(ErrorCode.ADVANCE_REQUEST_DECIDED, "Yêu cầu tạm ứng đã được xử lý");
        }
        return request;
    }

    private AdvanceRequestResponse finish(AdvanceRequest request, AdvanceRequestStatus status) {
        request.setStatus(status);
        request.setReviewedBy(CurrentUser.staffId());
        request.setReviewedAt(OffsetDateTime.now());
        return mapper.toResponse(requests.saveAndFlush(request));
    }

    private void checkLimit(long amount) {
        long limit = settings.longValue("payroll.advance_request_max_vnd")
                .orElseThrow(() -> new AppException(ErrorCode.SETTING_MISSING, "Chưa cấu hình hạn mức tạm ứng"));
        if (amount > limit) {
            throw new AppException(ErrorCode.ADVANCE_LIMIT_EXCEEDED, "Số tiền vượt hạn mức mỗi yêu cầu tạm ứng");
        }
    }

    private static PageRequest pagination(int page, int size) {
        return PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 100), Sort.by(Sort.Direction.DESC, "id"));
    }

    private PageResponse<AdvanceRequestResponse> toPage(Page<AdvanceRequest> page) {
        return new PageResponse<>(page, page.map(mapper::toResponse).getContent());
    }
}
