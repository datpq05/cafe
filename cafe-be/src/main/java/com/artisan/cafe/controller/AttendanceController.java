package com.artisan.cafe.controller;

import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.ApproveDayRequest;
import com.artisan.cafe.dto.request.CheckInRequest;
import com.artisan.cafe.dto.request.EditAttendanceRequest;
import com.artisan.cafe.dto.request.OvertimeRequest;
import com.artisan.cafe.dto.response.ApproveDayResponse;
import com.artisan.cafe.dto.response.AttendanceResponse;
import com.artisan.cafe.service.AttendanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Chấm công")
public class AttendanceController {

    private final AttendanceService service;

    @GetMapping("/api/admin/attendances")
    @Operation(summary = "Danh sách chấm công theo ngày")
    public List<AttendanceResponse> listByDate(@RequestParam(required = false) LocalDate date) {
        return service.listByDate(date);
    }

    @PatchMapping("/api/admin/attendances/{id}")
    @Operation(summary = "Quản lý sửa giờ chấm công kèm lý do")
    public AttendanceResponse editAttendance(@PathVariable long id,
                                             @Valid @RequestBody EditAttendanceRequest request) {
        return service.editAttendance(id, request);
    }

    @PostMapping("/api/admin/attendances/approve-day")
    @Operation(summary = "Duyệt công cả ngày cho nhân viên đủ giờ ra")
    public ApproveDayResponse approveDay(@Valid @RequestBody ApproveDayRequest request) {
        return service.approveDay(CurrentUser.staffId(), request);
    }

    @PostMapping("/api/admin/attendances/{id}/overtime")
    @Operation(summary = "Duyệt phút tăng ca")
    public AttendanceResponse approveOvertime(@PathVariable long id,
                                              @Valid @RequestBody OvertimeRequest request) {
        return service.approveOvertime(CurrentUser.staffId(), id, request);
    }

    @GetMapping("/api/me/attendances")
    @Operation(summary = "Lịch sử chấm công của nhân viên")
    public List<AttendanceResponse> myAttendances(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        return service.myAttendances(CurrentUser.staffId(), from, to);
    }

    @PostMapping("/api/me/check-in")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Nhân viên chấm vào")
    public AttendanceResponse checkIn(@RequestBody(required = false) CheckInRequest request) {
        return service.checkIn(CurrentUser.staffId(), request);
    }

    @PostMapping("/api/me/check-out")
    @Operation(summary = "Nhân viên chấm ra")
    public AttendanceResponse checkOut() {
        return service.checkOut(CurrentUser.staffId());
    }
}
