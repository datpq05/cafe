package com.artisan.cafe.controller;

import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.CopyWeekRequest;
import com.artisan.cafe.dto.request.CreateLeaveRequest;
import com.artisan.cafe.dto.request.CreateSwapRequest;
import com.artisan.cafe.dto.request.PublishWeekRequest;
import com.artisan.cafe.dto.request.ScheduleCellsRequest;
import com.artisan.cafe.dto.request.ShiftTemplateRequest;
import com.artisan.cafe.dto.response.CopyWeekResponse;
import com.artisan.cafe.dto.response.LeaveRequestResponse;
import com.artisan.cafe.dto.response.MySwapRequestResponse;
import com.artisan.cafe.dto.response.PublishWeekResponse;
import com.artisan.cafe.dto.response.ScheduleWeekResponse;
import com.artisan.cafe.dto.response.ShiftAssignmentResponse;
import com.artisan.cafe.dto.response.ShiftTemplateResponse;
import com.artisan.cafe.dto.response.SwapRequestResponse;
import com.artisan.cafe.service.ShiftService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Xếp ca, Đổi ca & Nghỉ phép")
public class ShiftController {

    private final ShiftService service;

    @GetMapping("/api/admin/shift-templates")
    @Operation(summary = "Danh sách mẫu ca")
    public List<ShiftTemplateResponse> listTemplates() {
        return service.listTemplates();
    }

    @PostMapping("/api/admin/shift-templates")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Tạo mẫu ca")
    public ShiftTemplateResponse createTemplate(@Valid @RequestBody ShiftTemplateRequest request) {
        return service.createTemplate(request);
    }

    @PutMapping("/api/admin/shift-templates/{id}")
    @Operation(summary = "Cập nhật mẫu ca")
    public ShiftTemplateResponse updateTemplate(@PathVariable long id,
                                                @Valid @RequestBody ShiftTemplateRequest request) {
        return service.updateTemplate(id, request);
    }

    @DeleteMapping("/api/admin/shift-templates/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Xóa mẫu ca")
    public void deleteTemplate(@PathVariable long id) {
        service.deleteTemplate(id);
    }

    @GetMapping("/api/admin/schedule")
    @Operation(summary = "Xem lịch ca theo tuần kèm cảnh báo thiếu người")
    public ScheduleWeekResponse getSchedule(@RequestParam(required = false) LocalDate week) {
        return service.getSchedule(week);
    }

    @PutMapping("/api/admin/schedule/cells")
    @Operation(summary = "Gán hoặc hủy ca trên bảng lịch")
    public ScheduleWeekResponse updateCells(@Valid @RequestBody ScheduleCellsRequest request) {
        return service.updateCells(request);
    }

    @PostMapping("/api/admin/schedule/copy-week")
    @Operation(summary = "Chép lịch tuần trước sang tuần đích")
    public CopyWeekResponse copyWeek(@Valid @RequestBody CopyWeekRequest request) {
        return service.copyWeek(request);
    }

    @PostMapping("/api/admin/schedule/publish")
    @Operation(summary = "Công bố lịch ca trong tuần")
    public PublishWeekResponse publishWeek(@Valid @RequestBody PublishWeekRequest request) {
        return service.publishWeek(request);
    }

    @GetMapping("/api/me/schedule")
    @Operation(summary = "Lịch ca đã công bố của nhân viên")
    public List<ShiftAssignmentResponse> mySchedule(@RequestParam(required = false) LocalDate week) {
        return service.mySchedule(CurrentUser.staffId(), week);
    }

    @GetMapping("/api/admin/swaps")
    @Operation(summary = "Danh sách yêu cầu đổi ca")
    public List<SwapRequestResponse> listSwaps(@RequestParam(required = false) String status) {
        return service.listSwaps(status);
    }

    @PostMapping("/api/me/swaps")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Nhân viên xin đổi ca")
    public SwapRequestResponse createSwap(@Valid @RequestBody CreateSwapRequest request) {
        return service.createSwap(CurrentUser.staffId(), request);
    }

    @GetMapping("/api/me/swaps")
    @Operation(summary = "Yêu cầu đổi ca do mình gửi hoặc gửi tới mình",
            description = "Chỉ nhân viên đăng nhập; kèm ca, người liên quan và cờ accept/decline/cancel. "
                    + "Sắp xếp theo createdAt giảm dần, rồi id giảm dần.")
    public List<MySwapRequestResponse> mySwaps() {
        return service.mySwaps(CurrentUser.staffId());
    }

    @PostMapping("/api/me/swaps/{id}/accept")
    @Operation(summary = "Đồng nghiệp đồng ý nhận đổi ca")
    public SwapRequestResponse acceptSwap(@PathVariable long id) {
        return service.acceptSwap(CurrentUser.staffId(), id);
    }

    @PostMapping("/api/me/swaps/{id}/decline")
    @Operation(summary = "Đồng nghiệp từ chối đổi ca")
    public SwapRequestResponse declineSwap(@PathVariable long id) {
        return service.declineSwap(CurrentUser.staffId(), id);
    }

    @PostMapping("/api/me/swaps/{id}/cancel")
    @Operation(summary = "Người xin tự hủy yêu cầu đổi ca")
    public SwapRequestResponse cancelSwap(@PathVariable long id) {
        return service.cancelSwap(CurrentUser.staffId(), id);
    }

    @PostMapping("/api/admin/swaps/{id}/approve")
    @Operation(summary = "Quản lý duyệt đổi ca")
    public SwapRequestResponse approveSwap(@PathVariable long id) {
        return service.approveSwap(CurrentUser.staffId(), id);
    }

    @PostMapping("/api/admin/swaps/{id}/reject")
    @Operation(summary = "Quản lý từ chối đổi ca")
    public SwapRequestResponse rejectSwap(@PathVariable long id) {
        return service.rejectSwap(CurrentUser.staffId(), id);
    }

    @GetMapping("/api/admin/leaves")
    @Operation(summary = "Danh sách đơn nghỉ phép")
    public List<LeaveRequestResponse> listLeaves(@RequestParam(required = false) String status) {
        return service.listLeaves(status);
    }

    @PostMapping("/api/me/leaves")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Nhân viên tạo đơn nghỉ phép")
    public LeaveRequestResponse createLeave(@Valid @RequestBody CreateLeaveRequest request) {
        return service.createLeave(CurrentUser.staffId(), request);
    }

    @PostMapping("/api/admin/leaves/{id}/approve")
    @Operation(summary = "Quản lý duyệt đơn nghỉ phép")
    public LeaveRequestResponse approveLeave(@PathVariable long id) {
        return service.approveLeave(CurrentUser.staffId(), id);
    }

    @PostMapping("/api/admin/leaves/{id}/reject")
    @Operation(summary = "Quản lý từ chối đơn nghỉ phép")
    public LeaveRequestResponse rejectLeave(@PathVariable long id) {
        return service.rejectLeave(CurrentUser.staffId(), id);
    }
}
