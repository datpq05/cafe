package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.EmployeeStatus;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.PayType;
import com.artisan.cafe.dto.request.ChangePasswordRequest;
import com.artisan.cafe.dto.request.CompensationRequest;
import com.artisan.cafe.dto.request.EmployeeCreateRequest;
import com.artisan.cafe.dto.request.EmployeeUpdateRequest;
import com.artisan.cafe.dto.request.SetPinRequest;
import com.artisan.cafe.dto.request.TerminateEmployeeRequest;
import com.artisan.cafe.dto.response.CompensationResponse;
import com.artisan.cafe.dto.response.EmployeeDetailResponse;
import com.artisan.cafe.dto.response.ResetPasswordResponse;
import com.artisan.cafe.dto.response.RoleSummaryResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.HrMapper;
import com.artisan.cafe.model.Compensation;
import com.artisan.cafe.model.Employee;
import com.artisan.cafe.model.Role;
import com.artisan.cafe.repository.CompensationRepository;
import com.artisan.cafe.repository.EmployeeRepository;
import com.artisan.cafe.repository.HrAdminReader;
import com.artisan.cafe.repository.PermissionReader;
import com.artisan.cafe.repository.RoleRepository;
import com.artisan.cafe.service.EmployeeService;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmployeeServiceImpl implements EmployeeService {

    private static final String TEMP_PASS_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final EmployeeRepository employees;
    private final RoleRepository roles;
    private final CompensationRepository compensations;
    private final HrAdminReader reader;
    private final PermissionReader permissions;
    private final HrMapper mapper;
    private final PasswordEncoder encoder;

    @Override
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public List<EmployeeDetailResponse> list(String status, String search) {
        List<Employee> all = employees.findAllByOrderByCodeAsc();
        String needle = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<Employee> filtered = all.stream()
                .filter(e -> status == null || status.isBlank() || status.equals(e.getStatus()))
                .filter(e -> needle.isEmpty()
                        || e.getCode().toLowerCase(Locale.ROOT).contains(needle)
                        || e.getFullName().toLowerCase(Locale.ROOT).contains(needle)
                        || (e.getUsername() != null && e.getUsername().toLowerCase(Locale.ROOT).contains(needle)))
                .toList();
        Map<Long, List<RoleSummaryResponse>> roleMap = reader.rolesByEmployeeIds(
                filtered.stream().map(Employee::getId).toList());
        return filtered.stream()
                .map(e -> mapper.toEmployeeDetail(e, roleMap.getOrDefault(e.getId(), List.of()), null))
                .toList();
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public EmployeeDetailResponse create(EmployeeCreateRequest request) {
        List<Long> roleIds = validateRoles(request.getRoleIds());
        String tempPassword = generateTempPassword();
        Employee e = new Employee();
        e.setCode(request.getCode().trim());
        e.setFullName(request.getFullName().trim());
        e.setPhone(blankToNull(request.getPhone()));
        e.setEmail(blankToNull(request.getEmail()));
        e.setPosition(request.getPosition().trim());
        e.setEmploymentType(request.getEmploymentType().name());
        e.setStatus(EmployeeStatus.ACTIVE.name());
        e.setUsername(request.getUsername().trim());
        e.setPasswordHash(encoder.encode(tempPassword));
        e.setHasInsurance(request.isHasInsurance());
        e.setHiredOn(request.getHiredOn());
        e.setMustChangePassword(true);
        employees.saveAndFlush(e);
        reader.replaceEmployeeRoles(e.getId(), roleIds);
        List<RoleSummaryResponse> assigned = reader.rolesByEmployeeIds(List.of(e.getId()))
                .getOrDefault(e.getId(), List.of());
        return mapper.toEmployeeDetail(e, assigned, tempPassword);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public EmployeeDetailResponse update(long id, EmployeeUpdateRequest request) {
        Employee e = employees.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy nhân viên"));
        List<Long> roleIds = validateRoles(request.getRoleIds());
        EmployeeStatus nextStatus = request.getStatus() != null
                ? request.getStatus() : EmployeeStatus.valueOf(e.getStatus());

        boolean wasActiveAdmin = EmployeeStatus.ACTIVE.name().equals(e.getStatus())
                && permissions.permissions(id).contains("USER_MANAGE");
        boolean willBeActiveAdmin = nextStatus == EmployeeStatus.ACTIVE
                && reader.rolesGrantDirectAdmin(roleIds);
        if (wasActiveAdmin && !willBeActiveAdmin && reader.countOtherActiveAdmins(id) == 0) {
            throw new AppException(ErrorCode.LAST_ADMIN, "Không thể gỡ quyền quản trị hoặc cho nghỉ người quản trị cuối cùng");
        }

        e.setFullName(request.getFullName().trim());
        e.setPhone(blankToNull(request.getPhone()));
        e.setEmail(blankToNull(request.getEmail()));
        e.setPosition(request.getPosition().trim());
        e.setEmploymentType(request.getEmploymentType().name());
        e.setHasInsurance(request.isHasInsurance());
        e.setStatus(nextStatus.name());
        if (nextStatus == EmployeeStatus.TERMINATED && e.getTerminatedOn() == null) {
            e.setTerminatedOn(reader.todayBusinessDate());
        } else if (nextStatus != EmployeeStatus.TERMINATED) {
            e.setTerminatedOn(null);
        }
        employees.saveAndFlush(e);
        reader.replaceEmployeeRoles(id, roleIds);
        if (nextStatus == EmployeeStatus.TERMINATED) {
            reader.cancelFutureShifts(id);
        }
        List<RoleSummaryResponse> assigned = reader.rolesByEmployeeIds(List.of(id))
                .getOrDefault(id, List.of());
        return mapper.toEmployeeDetail(e, assigned, null);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public ResetPasswordResponse resetPassword(long id) {
        Employee e = employees.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy nhân viên"));
        if (EmployeeStatus.TERMINATED.name().equals(e.getStatus())) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Nhân viên đã nghỉ việc");
        }
        String temp = generateTempPassword();
        e.setPasswordHash(encoder.encode(temp));
        e.setMustChangePassword(true);
        employees.saveAndFlush(e);

        ResetPasswordResponse res = new ResetPasswordResponse();
        res.setEmployeeId(id);
        res.setTemporaryPassword(temp);
        res.setMustChangePassword(true);
        return res;
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public EmployeeDetailResponse terminate(long id, TerminateEmployeeRequest request) {
        Employee e = employees.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy nhân viên"));
        if (!EmployeeStatus.TERMINATED.name().equals(e.getStatus())) {
            boolean wasActiveAdmin = EmployeeStatus.ACTIVE.name().equals(e.getStatus())
                    && permissions.permissions(id).contains("USER_MANAGE");
            if (wasActiveAdmin && reader.countOtherActiveAdmins(id) == 0) {
                throw new AppException(ErrorCode.LAST_ADMIN, "Không thể cho nghỉ nhân viên quản trị cuối cùng");
            }
            LocalDate terminatedOn = request != null && request.getTerminatedOn() != null
                    ? request.getTerminatedOn() : reader.todayBusinessDate();
            if (terminatedOn.isBefore(e.getHiredOn())) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Ngày nghỉ việc không thể trước ngày nhận việc");
            }
            e.setStatus(EmployeeStatus.TERMINATED.name());
            e.setTerminatedOn(terminatedOn);
            employees.saveAndFlush(e);
            reader.cancelFutureShifts(id);
        }
        List<RoleSummaryResponse> assigned = reader.rolesByEmployeeIds(List.of(id))
                .getOrDefault(id, List.of());
        return mapper.toEmployeeDetail(e, assigned, null);
    }

    @Override
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    public List<CompensationResponse> listCompensations(long employeeId) {
        if (!employees.existsById(employeeId)) {
            throw new NotFoundException("Không tìm thấy nhân viên");
        }
        return compensations.findByEmployeeIdOrderByValidFromDesc(employeeId).stream()
                .map(mapper::toCompensationResponse).toList();
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    public CompensationResponse addCompensation(long employeeId, CompensationRequest request) {
        if (!employees.existsById(employeeId)) {
            throw new NotFoundException("Không tìm thấy nhân viên");
        }
        if (request.getPayType() == PayType.MONTHLY
                && (request.getStandardDays() == null || request.getStandardDays() < 1 || request.getStandardDays() > 31)) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Lương tháng cần số ngày công chuẩn từ 1 đến 31");
        }

        LocalDate validFrom = request.getValidFrom();
        for (Compensation existing : compensations.findByEmployeeIdOrderByValidFromDesc(employeeId)) {
            if (existing.getValidFrom().isBefore(validFrom)
                    && (existing.getValidTo() == null || !existing.getValidTo().isBefore(validFrom))) {
                existing.setValidTo(validFrom.minusDays(1));
                compensations.save(existing);
            }
        }
        compensations.flush();

        Compensation comp = new Compensation();
        comp.setEmployeeId(employeeId);
        comp.setValidFrom(validFrom);
        comp.setPayType(request.getPayType().name());
        comp.setAmount(request.getAmount());
        comp.setStandardDays(request.getPayType() == PayType.MONTHLY ? request.getStandardDays() : null);
        comp.setAllowance(request.getAllowance());
        compensations.saveAndFlush(comp);
        return mapper.toCompensationResponse(comp);
    }

    @Override
    @Transactional
    public void changeMyPassword(long employeeId, ChangePasswordRequest request) {
        Employee e = employees.findForUpdate(employeeId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy nhân viên"));
        if (e.getPasswordHash() == null || !encoder.matches(request.getCurrentPassword(), e.getPasswordHash())) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Mật khẩu hiện tại không đúng");
        }
        e.setPasswordHash(encoder.encode(request.getNewPassword()));
        e.setMustChangePassword(false);
        employees.saveAndFlush(e);
    }

    @Override
    @Transactional
    public void setMyPin(long employeeId, SetPinRequest request) {
        String pin = request.getPin();
        validatePinStrength(pin);
        Employee e = employees.findForUpdate(employeeId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy nhân viên"));
        e.setPinHash(encoder.encode(pin));
        employees.saveAndFlush(e);
    }

    private List<Long> validateRoles(List<Long> rawIds) {
        List<Long> distinct = rawIds.stream().distinct().toList();
        List<Role> found = roles.findAllById(distinct);
        if (found.size() != distinct.size()) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Vai trò không tồn tại");
        }
        return distinct;
    }

    private static void validatePinStrength(String pin) {
        if (pin == null || !pin.matches("^\\d{4,6}$")) {
            throw new AppException(ErrorCode.INVALID_INPUT, "PIN phải gồm 4 đến 6 chữ số");
        }
        boolean allSame = pin.chars().distinct().count() == 1;
        boolean asc = true;
        boolean desc = true;
        for (int i = 1; i < pin.length(); i++) {
            int diff = pin.charAt(i) - pin.charAt(i - 1);
            if (diff != 1) {
                asc = false;
            }
            if (diff != -1) {
                desc = false;
            }
        }
        if (allSame || asc || desc) {
            throw new AppException(ErrorCode.INVALID_INPUT, "PIN không được trùng lặp ký tự hoặc dãy số liên tiếp");
        }
    }

    private static String generateTempPassword() {
        StringBuilder sb = new StringBuilder(12);
        for (int i = 0; i < 12; i++) {
            sb.append(TEMP_PASS_CHARS.charAt(RANDOM.nextInt(TEMP_PASS_CHARS.length())));
        }
        return sb.toString();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
