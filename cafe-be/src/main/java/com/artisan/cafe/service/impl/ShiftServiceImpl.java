package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.EmployeeStatus;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.LeaveStatus;
import com.artisan.cafe.common.enums.ShiftAssignmentStatus;
import com.artisan.cafe.common.enums.SwapRequestStatus;
import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.CopyWeekRequest;
import com.artisan.cafe.dto.request.CreateLeaveRequest;
import com.artisan.cafe.dto.request.CreateSwapRequest;
import com.artisan.cafe.dto.request.PublishWeekRequest;
import com.artisan.cafe.dto.request.ScheduleCellRequest;
import com.artisan.cafe.dto.request.ScheduleCellsRequest;
import com.artisan.cafe.dto.request.ShiftTemplateRequest;
import com.artisan.cafe.dto.response.CopyWeekResponse;
import com.artisan.cafe.dto.response.LeaveRequestResponse;
import com.artisan.cafe.dto.response.MySwapRequestResponse;
import com.artisan.cafe.dto.response.PublishWeekResponse;
import com.artisan.cafe.dto.response.ScheduleWeekResponse;
import com.artisan.cafe.dto.response.ShiftAssignmentResponse;
import com.artisan.cafe.dto.response.ShiftTemplateResponse;
import com.artisan.cafe.dto.response.SkippedShiftResponse;
import com.artisan.cafe.dto.response.SwapRequestResponse;
import com.artisan.cafe.dto.response.UnderstaffedWarningResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.SwapRequestMapper;
import com.artisan.cafe.model.Employee;
import com.artisan.cafe.model.LeaveRequest;
import com.artisan.cafe.model.ShiftAssignment;
import com.artisan.cafe.model.ShiftSwapRequest;
import com.artisan.cafe.repository.EmployeeRepository;
import com.artisan.cafe.repository.HrAdminReader;
import com.artisan.cafe.repository.LeaveRequestRepository;
import com.artisan.cafe.repository.ScheduleReader;
import com.artisan.cafe.repository.ShiftAssignmentRepository;
import com.artisan.cafe.repository.ShiftSwapRequestRepository;
import com.artisan.cafe.service.ShiftService;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ShiftServiceImpl implements ShiftService {

    private static final ZoneId STORE_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ShiftAssignmentRepository assignments;
    private final ShiftSwapRequestRepository swaps;
    private final LeaveRequestRepository leaves;
    private final EmployeeRepository employees;
    private final ScheduleReader reader;
    private final HrAdminReader hrReader;
    private final SwapRequestMapper swapMapper;

    @Override
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public List<ShiftTemplateResponse> listTemplates() {
        return reader.listTemplates();
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public ShiftTemplateResponse createTemplate(ShiftTemplateRequest request) {
        return reader.insertTemplate(
                request.getCode().trim().toUpperCase(),
                request.getName().trim(),
                request.getStartTime(),
                request.getEndTime(),
                sanitizeMinStaff(request.getMinStaff()));
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public ShiftTemplateResponse updateTemplate(long id, ShiftTemplateRequest request) {
        reader.findTemplateById(id).orElseThrow(() -> new NotFoundException("Không tìm thấy mẫu ca"));
        return reader.updateTemplate(
                id,
                request.getCode().trim().toUpperCase(),
                request.getName().trim(),
                request.getStartTime(),
                request.getEndTime(),
                sanitizeMinStaff(request.getMinStaff()));
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public void deleteTemplate(long id) {
        if (reader.deleteTemplate(id) == 0) {
            throw new NotFoundException("Không tìm thấy mẫu ca");
        }
    }

    @Override
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public ScheduleWeekResponse getSchedule(LocalDate week) {
        LocalDate start = weekStart(week);
        return buildWeekResponse(start);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public ScheduleWeekResponse updateCells(ScheduleCellsRequest request) {
        LocalDate minDate = null;
        for (ScheduleCellRequest cell : request.getCells()) {
            if (minDate == null || cell.getDate().isBefore(minDate)) {
                minDate = cell.getDate();
            }
            Employee emp = employees.findById(cell.getEmployeeId())
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy nhân viên"));

            if (cell.getTemplateCode() == null || cell.getTemplateCode().isBlank()) {
                cancelCell(cell);
                continue;
            }
            ShiftTemplateResponse tpl = reader.findTemplateByCode(cell.getTemplateCode().trim())
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy mẫu ca " + cell.getTemplateCode()));
            OffsetDateTime startsAt = shiftStart(cell.getDate(), tpl);
            OffsetDateTime endsAt = shiftEnd(cell.getDate(), tpl);
            if (reader.hasOverlappingShift(emp.getId(), startsAt, endsAt, null)) {
                throw new AppException(ErrorCode.SHIFT_OVERLAP,
                        "Nhân viên " + emp.getFullName() + " đã có ca chồng giờ ngày " + cell.getDate());
            }
            reader.assignShift(emp.getId(), cell.getDate(), tpl.getCode());
        }
        assignments.flush();
        return buildWeekResponse(weekStart(minDate));
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public CopyWeekResponse copyWeek(CopyWeekRequest request) {
        LocalDate targetStart = weekStart(request.getTargetWeek());
        LocalDate sourceStart = request.getSourceWeek() != null
                ? weekStart(request.getSourceWeek()) : targetStart.minusWeeks(1);
        LocalDate sourceEnd = sourceStart.plusDays(6);

        List<ShiftAssignmentResponse> sourceAssignments = reader.weekAssignments(sourceStart, sourceEnd, null, false);
        Map<String, ShiftTemplateResponse> tplByCode = new LinkedHashMap<>();
        reader.listTemplates().forEach(t -> tplByCode.put(t.getCode(), t));

        int copied = 0;
        List<SkippedShiftResponse> skipped = new ArrayList<>();
        for (ShiftAssignmentResponse src : sourceAssignments) {
            if (src.getTemplateCode() == null) {
                continue;
            }
            LocalDate targetDate = src.getWorkDate().plusDays(
                    java.time.temporal.ChronoUnit.DAYS.between(sourceStart, targetStart));
            Employee emp = employees.findById(src.getEmployeeId()).orElse(null);
            if (emp == null || !EmployeeStatus.ACTIVE.name().equals(emp.getStatus())) {
                skipped.add(skipped(src, targetDate, "EMPLOYEE_INACTIVE"));
                continue;
            }
            if (reader.hasApprovedLeave(emp.getId(), targetDate)) {
                skipped.add(skipped(src, targetDate, "ON_LEAVE"));
                continue;
            }
            ShiftTemplateResponse tpl = tplByCode.get(src.getTemplateCode());
            if (tpl == null) {
                continue;
            }
            if (reader.hasOverlappingShift(emp.getId(), shiftStart(targetDate, tpl), shiftEnd(targetDate, tpl), null)) {
                skipped.add(skipped(src, targetDate, "SHIFT_OVERLAP"));
                continue;
            }
            reader.assignShift(emp.getId(), targetDate, tpl.getCode());
            copied++;
        }
        CopyWeekResponse response = new CopyWeekResponse();
        response.setCopiedCount(copied);
        response.setSkipped(skipped);
        return response;
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public PublishWeekResponse publishWeek(PublishWeekRequest request) {
        LocalDate start = weekStart(request.getWeek());
        int published = reader.publishWeek(start, start.plusDays(6));
        PublishWeekResponse response = new PublishWeekResponse();
        response.setPublishedCount(published);
        return response;
    }

    @Override
    public List<ShiftAssignmentResponse> mySchedule(long employeeId, LocalDate week) {
        LocalDate start = weekStart(week);
        return reader.weekAssignments(start, start.plusDays(6), employeeId, true);
    }

    @Override
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public List<SwapRequestResponse> listSwaps(String status) {
        return reader.listSwaps(status, null);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public List<MySwapRequestResponse> mySwaps(long employeeId) {
        if (employeeId != CurrentUser.staffId()) {
            throw new AccessDeniedException("Chỉ được xem yêu cầu đổi ca của chính mình");
        }
        return reader.listSwaps(null, employeeId).stream()
                .map(swap -> swapMapper.toMyResponse(swap, employeeId)).toList();
    }

    @Override
    @Transactional
    public SwapRequestResponse createSwap(long employeeId, CreateSwapRequest request) {
        ShiftAssignment assignment = assignments.findForUpdate(request.getAssignmentId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy ca phân công"));
        if (!assignment.getEmployeeId().equals(employeeId)) {
            throw new AppException(ErrorCode.SWAP_INVALID, "Ca không thuộc người yêu cầu");
        }
        Employee peer = employees.findById(request.getSwapWithEmployeeId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đồng nghiệp"));
        if (!EmployeeStatus.ACTIVE.name().equals(peer.getStatus())) {
            throw new AppException(ErrorCode.SWAP_INVALID, "Đồng nghiệp không còn hoạt động");
        }
        ShiftSwapRequest req = new ShiftSwapRequest();
        req.setAssignmentId(assignment.getId());
        req.setRequestedBy(employeeId);
        req.setSwapWith(peer.getId());
        req.setStatus(SwapRequestStatus.REQUESTED.name());
        swaps.saveAndFlush(req);
        return findSwapResponse(req.getId());
    }

    @Override
    @Transactional
    public SwapRequestResponse acceptSwap(long employeeId, long swapId) {
        ShiftSwapRequest req = swaps.findForUpdate(swapId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy yêu cầu đổi ca"));
        if (!req.getSwapWith().equals(employeeId)) {
            throw new AccessDeniedException("Chỉ người được mời đổi ca mới có thể đồng ý");
        }
        if (!SwapRequestStatus.REQUESTED.name().equals(req.getStatus())) {
            throw new AppException(ErrorCode.SWAP_INVALID, "Yêu cầu không ở trạng thái chờ đồng ý");
        }
        req.setStatus(SwapRequestStatus.ACCEPTED.name());
        swaps.saveAndFlush(req);
        return findSwapResponse(swapId);
    }

    @Override
    @Transactional
    public SwapRequestResponse declineSwap(long employeeId, long swapId) {
        ShiftSwapRequest req = swaps.findForUpdate(swapId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy yêu cầu đổi ca"));
        if (!req.getSwapWith().equals(employeeId)) {
            throw new AccessDeniedException("Chỉ người được mời đổi ca mới có thể từ chối");
        }
        req.setStatus(SwapRequestStatus.REJECTED.name());
        req.setDecidedBy(employeeId);
        swaps.saveAndFlush(req);
        return findSwapResponse(swapId);
    }

    @Override
    @Transactional
    public SwapRequestResponse cancelSwap(long employeeId, long swapId) {
        ShiftSwapRequest req = swaps.findForUpdate(swapId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy yêu cầu đổi ca"));
        if (!req.getRequestedBy().equals(employeeId)) {
            throw new AccessDeniedException("Chỉ người tạo yêu cầu mới có thể hủy");
        }
        req.setStatus(SwapRequestStatus.CANCELLED.name());
        swaps.saveAndFlush(req);
        return findSwapResponse(swapId);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public SwapRequestResponse approveSwap(long managerId, long swapId) {
        ShiftSwapRequest req = swaps.findForUpdate(swapId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy yêu cầu đổi ca"));
        ShiftAssignment assignment = assignments.findForUpdate(req.getAssignmentId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy ca phân công"));
        if (SwapRequestStatus.ACCEPTED.name().equals(req.getStatus())
                && reader.hasOverlappingShift(req.getSwapWith(), assignment.getStartsAt(), assignment.getEndsAt(), assignment.getId())) {
            throw new AppException(ErrorCode.SHIFT_OVERLAP, "Đồng nghiệp nhận ca bị chồng giờ ngày " + assignment.getWorkDate());
        }
        req.setStatus(SwapRequestStatus.APPROVED.name());
        req.setDecidedBy(managerId);
        swaps.saveAndFlush(req);
        return findSwapResponse(swapId);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public SwapRequestResponse rejectSwap(long managerId, long swapId) {
        ShiftSwapRequest req = swaps.findForUpdate(swapId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy yêu cầu đổi ca"));
        req.setStatus(SwapRequestStatus.REJECTED.name());
        req.setDecidedBy(managerId);
        swaps.saveAndFlush(req);
        return findSwapResponse(swapId);
    }

    @Override
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public List<LeaveRequestResponse> listLeaves(String status) {
        return reader.listLeaves(status, null);
    }

    @Override
    @Transactional
    public LeaveRequestResponse createLeave(long employeeId, CreateLeaveRequest request) {
        if (request.getToDate().isBefore(request.getFromDate())) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Ngày kết thúc phải từ ngày bắt đầu trở đi");
        }
        LeaveRequest lr = new LeaveRequest();
        lr.setEmployeeId(employeeId);
        lr.setFromDate(request.getFromDate());
        lr.setToDate(request.getToDate());
        lr.setKind(request.getKind().name());
        lr.setReason(blankToNull(request.getReason()));
        lr.setStatus(LeaveStatus.REQUESTED.name());
        leaves.saveAndFlush(lr);
        return findLeaveResponse(lr.getId());
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public LeaveRequestResponse approveLeave(long managerId, long leaveId) {
        return decideLeave(managerId, leaveId, LeaveStatus.APPROVED);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public LeaveRequestResponse rejectLeave(long managerId, long leaveId) {
        return decideLeave(managerId, leaveId, LeaveStatus.REJECTED);
    }

    private LeaveRequestResponse decideLeave(long managerId, long leaveId, LeaveStatus targetStatus) {
        LeaveRequest lr = leaves.findForUpdate(leaveId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn nghỉ phép"));
        if (!LeaveStatus.REQUESTED.name().equals(lr.getStatus())) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Đơn nghỉ phép đã được xử lý");
        }
        lr.setStatus(targetStatus.name());
        lr.setDecidedBy(managerId);
        leaves.saveAndFlush(lr);
        return findLeaveResponse(leaveId);
    }

    private void cancelCell(ScheduleCellRequest cell) {
        if (cell.getAssignmentId() != null) {
            ShiftAssignment sa = assignments.findForUpdate(cell.getAssignmentId())
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy ca phân công"));
            sa.setStatus(ShiftAssignmentStatus.CANCELLED.name());
            assignments.saveAndFlush(sa);
            return;
        }
        List<ShiftAssignment> list = assignments.findByEmployeeIdAndWorkDateAndStatusNot(
                cell.getEmployeeId(), cell.getDate(), ShiftAssignmentStatus.CANCELLED.name());
        for (ShiftAssignment sa : list) {
            sa.setStatus(ShiftAssignmentStatus.CANCELLED.name());
            assignments.save(sa);
        }
        assignments.flush();
    }

    private ScheduleWeekResponse buildWeekResponse(LocalDate weekStart) {
        LocalDate weekEnd = weekStart.plusDays(6);
        List<ShiftAssignmentResponse> items = reader.weekAssignments(weekStart, weekEnd, null, false);
        List<ShiftTemplateResponse> allTemplates = reader.listTemplates();

        List<UnderstaffedWarningResponse> warnings = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate day = weekStart.plusDays(i);
            for (ShiftTemplateResponse tpl : allTemplates) {
                if (tpl.getMinStaff() == null || tpl.getMinStaff().isEmpty()) {
                    continue;
                }
                for (Map.Entry<String, Integer> entry : tpl.getMinStaff().entrySet()) {
                    int required = entry.getValue() == null ? 0 : entry.getValue();
                    if (required <= 0) {
                        continue;
                    }
                    String pos = entry.getKey();
                    int actual = (int) items.stream()
                            .filter(a -> a.getWorkDate().equals(day)
                                    && tpl.getId().equals(a.getTemplateId())
                                    && pos.equals(a.getPosition()))
                            .count();
                    if (actual < required) {
                        UnderstaffedWarningResponse w = new UnderstaffedWarningResponse();
                        w.setWorkDate(day);
                        w.setTemplateId(tpl.getId());
                        w.setTemplateCode(tpl.getCode());
                        w.setTemplateName(tpl.getName());
                        w.setPosition(pos);
                        w.setRequired(required);
                        w.setActual(actual);
                        warnings.add(w);
                    }
                }
            }
        }

        ScheduleWeekResponse response = new ScheduleWeekResponse();
        response.setWeekStart(weekStart);
        response.setWeekEnd(weekEnd);
        response.setAssignments(items);
        response.setUnderstaffedWarnings(warnings);
        return response;
    }

    private SwapRequestResponse findSwapResponse(long id) {
        return reader.listSwaps(null, null).stream()
                .filter(s -> s.getId() == id).findFirst()
                .orElseThrow(() -> new NotFoundException("Không tìm thấy yêu cầu đổi ca"));
    }

    private LeaveRequestResponse findLeaveResponse(long id) {
        return reader.listLeaves(null, null).stream()
                .filter(l -> l.getId() == id).findFirst()
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn nghỉ phép"));
    }

    private LocalDate weekStart(LocalDate date) {
        LocalDate base = date != null ? date : hrReader.todayBusinessDate();
        return base.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private static OffsetDateTime shiftStart(LocalDate workDate, ShiftTemplateResponse tpl) {
        return ZonedDateTime.of(workDate, tpl.getStartTime(), STORE_ZONE).toOffsetDateTime();
    }

    private static OffsetDateTime shiftEnd(LocalDate workDate, ShiftTemplateResponse tpl) {
        LocalDate endDate = !tpl.getEndTime().isAfter(tpl.getStartTime()) ? workDate.plusDays(1) : workDate;
        return ZonedDateTime.of(endDate, tpl.getEndTime(), STORE_ZONE).toOffsetDateTime();
    }

    private static Map<String, Integer> sanitizeMinStaff(Map<String, Integer> raw) {
        Map<String, Integer> clean = new LinkedHashMap<>();
        if (raw != null) {
            raw.forEach((k, v) -> {
                if (k != null && !k.isBlank() && v != null && v >= 0) {
                    clean.put(k.trim(), v);
                }
            });
        }
        return clean;
    }

    private static SkippedShiftResponse skipped(ShiftAssignmentResponse src, LocalDate date, String reason) {
        SkippedShiftResponse s = new SkippedShiftResponse();
        s.setEmployeeId(src.getEmployeeId());
        s.setEmployeeCode(src.getEmployeeCode());
        s.setEmployeeName(src.getEmployeeName());
        s.setWorkDate(date);
        s.setTemplateCode(src.getTemplateCode());
        s.setReason(reason);
        return s;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
