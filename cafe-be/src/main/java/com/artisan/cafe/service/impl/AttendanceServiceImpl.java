package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.AttendanceMethod;
import com.artisan.cafe.common.enums.AttendanceStatus;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.configuration.RequestIp;
import com.artisan.cafe.dto.request.ApproveDayRequest;
import com.artisan.cafe.dto.request.CheckInRequest;
import com.artisan.cafe.dto.request.EditAttendanceRequest;
import com.artisan.cafe.dto.request.OvertimeRequest;
import com.artisan.cafe.dto.response.ApproveDayResponse;
import com.artisan.cafe.dto.response.AttendanceResponse;
import com.artisan.cafe.dto.response.MissingCheckOutResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.model.Attendance;
import com.artisan.cafe.model.Employee;
import com.artisan.cafe.model.ShiftAssignment;
import com.artisan.cafe.repository.AttendanceReader;
import com.artisan.cafe.repository.AttendanceRepository;
import com.artisan.cafe.repository.EmployeeRepository;
import com.artisan.cafe.repository.HrAdminReader;
import com.artisan.cafe.repository.SettingReader;
import com.artisan.cafe.repository.ShiftAssignmentRepository;
import com.artisan.cafe.service.AttendanceService;
import com.artisan.cafe.utils.AttendanceCalculator;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AttendanceServiceImpl implements AttendanceService {

    private final AttendanceRepository attendances;
    private final AttendanceReader reader;
    private final ShiftAssignmentRepository assignments;
    private final EmployeeRepository employees;
    private final HrAdminReader hrReader;
    private final SettingReader settings;

    @Override
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public List<AttendanceResponse> listByDate(LocalDate date) {
        LocalDate target = date != null ? date : hrReader.todayBusinessDate();
        return reader.findByDate(target);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public AttendanceResponse editAttendance(long id, EditAttendanceRequest request) {
        Attendance att = attendances.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy lượt chấm công"));
        if (AttendanceStatus.APPROVED.name().equals(att.getStatus())) {
            throw new AppException(ErrorCode.ATTENDANCE_LOCKED, "Công đã duyệt, không thể sửa");
        }
        OffsetDateTime nextIn = request.getCheckIn() != null ? request.getCheckIn() : att.getCheckIn();
        OffsetDateTime nextOut = request.getCheckOut() != null ? request.getCheckOut() : att.getCheckOut();
        if (nextOut != null && !nextOut.isAfter(nextIn)) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Giờ chấm ra phải sau giờ chấm vào");
        }
        att.setCheckIn(nextIn);
        att.setCheckOut(nextOut);
        att.setEditReason(request.getEditReason().trim());
        att.setMissingMinutes(recomputeMissing(att));
        attendances.saveAndFlush(att);
        return reader.findById(id).orElseThrow();
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public ApproveDayResponse approveDay(long managerId, ApproveDayRequest request) {
        List<Attendance> open = attendances.findByWorkDateAndStatusOrderByCheckInAsc(
                request.getDate(), AttendanceStatus.OPEN.name());
        int approved = 0;
        List<MissingCheckOutResponse> missing = new ArrayList<>();
        for (Attendance att : open) {
            if (att.getCheckOut() == null) {
                Employee emp = employees.findById(att.getEmployeeId()).orElse(null);
                MissingCheckOutResponse m = new MissingCheckOutResponse();
                m.setAttendanceId(att.getId());
                m.setEmployeeId(att.getEmployeeId());
                m.setEmployeeCode(emp != null ? emp.getCode() : null);
                m.setEmployeeName(emp != null ? emp.getFullName() : null);
                m.setCheckIn(att.getCheckIn());
                missing.add(m);
                continue;
            }
            att.setMissingMinutes(recomputeMissing(att));
            att.setStatus(AttendanceStatus.APPROVED.name());
            att.setApprovedBy(managerId);
            attendances.save(att);
            approved++;
        }
        attendances.flush();

        ApproveDayResponse res = new ApproveDayResponse();
        res.setApprovedCount(approved);
        res.setMissingCheckOut(missing);
        return res;
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('SHIFT_MANAGE')")
    public AttendanceResponse approveOvertime(long managerId, long id, OvertimeRequest request) {
        Attendance att = attendances.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy lượt chấm công"));
        if (AttendanceStatus.APPROVED.name().equals(att.getStatus())) {
            throw new AppException(ErrorCode.ATTENDANCE_LOCKED, "Công đã duyệt, không thể sửa tăng ca");
        }
        att.setOvertimeMinutes(request.getOvertimeMinutes());
        att.setOvertimeApprovedBy(request.getOvertimeMinutes() > 0 ? managerId : null);
        attendances.saveAndFlush(att);
        return reader.findById(id).orElseThrow();
    }

    @Override
    public List<AttendanceResponse> myAttendances(long employeeId, LocalDate from, LocalDate to) {
        return reader.findByEmployee(employeeId, from, to);
    }

    @Override
    @Transactional
    public AttendanceResponse checkIn(long employeeId, CheckInRequest request) {
        String ip = RequestIp.current();
        List<String> allowed = reader.allowedIps();
        if (!allowed.isEmpty() && (ip == null || ip.isBlank() || !allowed.contains(ip))) {
            throw new AppException(ErrorCode.ATTENDANCE_IP_BLOCKED, "Chỉ được chấm công từ Wi-Fi của quán");
        }
        if (attendances.findFirstByEmployeeIdAndCheckOutIsNullOrderByCheckInDesc(employeeId).isPresent()) {
            throw new AppException(ErrorCode.ATTENDANCE_ALREADY_OPEN, "Bạn đã chấm vào trước đó và chưa chấm ra");
        }

        OffsetDateTime now = OffsetDateTime.now();
        int earlyMinutes = settings.integer("attendance.early_minutes", 60);
        var matched = reader.findNearestShift(employeeId, now, earlyMinutes);
        Long assignmentId = matched.map(AttendanceReader.MatchedShift::id).orElse(null);
        LocalDate workDate = matched.map(AttendanceReader.MatchedShift::workDate)
                .orElseGet(hrReader::todayBusinessDate);
        boolean outsideShift = matched.isEmpty();
        AttendanceMethod method = request != null && request.getMethod() != null
                ? request.getMethod() : AttendanceMethod.PHONE;

        long id = reader.insertCheckIn(employeeId, assignmentId, workDate, now, method.name(), outsideShift, ip);
        return reader.findById(id).orElseThrow();
    }

    @Override
    @Transactional
    public AttendanceResponse checkOut(long employeeId) {
        Attendance att = attendances.findFirstByEmployeeIdAndCheckOutIsNullOrderByCheckInDesc(employeeId)
                .orElseThrow(() -> new AppException(ErrorCode.ATTENDANCE_NOT_OPEN, "Không có lượt chấm vào đang mở"));
        OffsetDateTime now = OffsetDateTime.now();
        if (!now.isAfter(att.getCheckIn())) {
            now = att.getCheckIn().plusSeconds(1);
        }
        att.setCheckOut(now);
        att.setMissingMinutes(recomputeMissing(att));
        attendances.saveAndFlush(att);
        return reader.findById(att.getId()).orElseThrow();
    }

    @Override
    @Transactional
    public void checkInForPos(long employeeId) {
        if (attendances.findFirstByEmployeeIdAndCheckOutIsNullOrderByCheckInDesc(employeeId).isPresent()) {
            return;
        }
        CheckInRequest req = new CheckInRequest();
        req.setMethod(AttendanceMethod.POS);
        checkIn(employeeId, req);
    }

    private int recomputeMissing(Attendance att) {
        if (att.getAssignmentId() == null || att.getCheckOut() == null) {
            return 0;
        }
        ShiftAssignment sa = assignments.findById(att.getAssignmentId()).orElse(null);
        if (sa == null) {
            return 0;
        }
        int grace = settings.integer("attendance.grace_minutes", 5);
        return AttendanceCalculator.missingMinutes(
                sa.getStartsAt(), sa.getEndsAt(), att.getCheckIn(), att.getCheckOut(), grace);
    }
}
