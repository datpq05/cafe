package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.CashShiftStatus;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.CloseCashShiftRequest;
import com.artisan.cafe.dto.request.OpenCashShiftRequest;
import com.artisan.cafe.dto.response.CashShiftResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.CashShiftMapper;
import com.artisan.cafe.model.CashShift;
import com.artisan.cafe.repository.CashShiftReader;
import com.artisan.cafe.repository.CashShiftRepository;
import com.artisan.cafe.service.AttendanceService;
import com.artisan.cafe.service.CashShiftService;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CashShiftServiceImpl implements CashShiftService {

    public static final String DEFAULT_REGISTER = "POS-1";
    private static final String PAYMENTS_TOPIC = "/topic/staff/payments";

    private final CashShiftRepository shifts;
    private final CashShiftReader reader;
    private final CashShiftMapper mapper;
    private final AfterCommitPublisher publisher;
    private final AttendanceService attendances;
    private final EntityManager em;

    @Override
    @PreAuthorize("hasAuthority('CASH_SHIFT')")
    public void requireCashShift() {
        // Chỉ để kiểm quyền trước Idempotency.
    }

    @Override
    @PreAuthorize("hasAuthority('CASH_SHIFT')")
    public CashShiftResponse current(String register) {
        String reg = normalizeRegister(register);
        CashShift shift = shifts.findByRegisterAndStatus(reg, CashShiftStatus.OPEN)
                .orElseThrow(() -> new NotFoundException("Chưa có ca két đang mở cho quầy " + reg));
        return enrich(shift, true);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('CASH_SHIFT')")
    public CashShiftResponse open(OpenCashShiftRequest request) {
        long employeeId = requireEmployee();
        String reg = normalizeRegister(request.getRegister());
        if (shifts.findByRegisterAndStatus(reg, CashShiftStatus.OPEN).isPresent()) {
            throw new AppException(ErrorCode.CASH_SHIFT_ALREADY_OPEN, "Quầy " + reg + " đã có ca két đang mở");
        }
        CashShift shift = new CashShift();
        shift.setRegister(reg);
        shift.setOpenedBy(employeeId);
        shift.setOpeningCash(request.getOpeningCash());
        shifts.saveAndFlush(shift);
        em.refresh(shift);
        if (Boolean.TRUE.equals(request.getClockIn())) {
            attendances.checkInForPos(employeeId);
        }
        publisher.publish(PAYMENTS_TOPIC, shift.getId(), shift.getStatus().name());
        return enrich(shift, false);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('CASH_SHIFT')")
    public CashShiftResponse close(long id, CloseCashShiftRequest request) {
        long employeeId = requireEmployee();
        CashShift shift = shifts.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy ca két"));
        if (shift.getStatus() != CashShiftStatus.OPEN) {
            throw new AppException(ErrorCode.CASH_SHIFT_INVALID_STATE, "Ca két không ở trạng thái đang mở");
        }
        shift.setStatus(CashShiftStatus.CLOSED);
        shift.setClosedBy(employeeId);
        shift.setClosedAt(OffsetDateTime.now());
        shift.setCountedCash(request.getCountedCash());
        shift.setReason(OrderItemAssembler.blankToNull(request.getReason()));
        shift.setLeftForNext(request.getLeftForNext());
        shift.setHandedTo(request.getHandedTo());
        em.flush();
        em.refresh(shift);
        publisher.publish(PAYMENTS_TOPIC, shift.getId(), shift.getStatus().name());
        return enrich(shift, true);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('CASH_APPROVE')")
    public CashShiftResponse approve(long id) {
        long employeeId = requireEmployee();
        CashShift shift = shifts.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy ca két"));
        if (shift.getStatus() != CashShiftStatus.CLOSED) {
            throw new AppException(ErrorCode.CASH_SHIFT_INVALID_STATE, "Chỉ duyệt được ca két đã chốt");
        }
        shift.setStatus(CashShiftStatus.APPROVED);
        shift.setApprovedBy(employeeId);
        em.flush();
        em.refresh(shift);
        publisher.publish(PAYMENTS_TOPIC, shift.getId(), shift.getStatus().name());
        return enrich(shift, false);
    }

    private CashShiftResponse enrich(CashShift shift, boolean includeUnpaidWarnings) {
        CashShiftResponse response = mapper.toResponse(shift);
        var breakdown = reader.breakdown(shift.getId());
        response.setCashSales(breakdown.getCashSales());
        response.setCashRefunds(breakdown.getCashRefunds());
        response.setCashIn(breakdown.getCashIn());
        response.setCashOut(breakdown.getCashOut());
        if (response.getExpectedCash() == null) {
            response.setExpectedCash(breakdown.getExpectedCash());
        }
        response.setUnpaidDineInOrders(includeUnpaidWarnings ? mapper.toWarnings(reader.unpaidDineInOrders()) : List.of());
        return response;
    }

    public static String normalizeRegister(String register) {
        return register == null || register.isBlank() ? DEFAULT_REGISTER : register.trim();
    }

    private static long requireEmployee() {
        return CurrentUser.employeeId().orElseThrow(() -> new AccessDeniedException("Cần tài khoản nhân viên"));
    }
}
