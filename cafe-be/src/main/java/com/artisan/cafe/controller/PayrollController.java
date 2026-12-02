package com.artisan.cafe.controller;

import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.configuration.IdempotencyRequest;
import com.artisan.cafe.dto.request.CreateAdvanceRequest;
import com.artisan.cafe.dto.request.CreatePayrollPeriodRequest;
import com.artisan.cafe.dto.request.PatchPayslipRequest;
import com.artisan.cafe.dto.request.PayPayrollRequest;
import com.artisan.cafe.dto.response.PayrollDetailResponse;
import com.artisan.cafe.dto.response.PayrollPeriodResponse;
import com.artisan.cafe.dto.response.PayslipResponse;
import com.artisan.cafe.dto.response.SendPayslipsResponse;
import com.artisan.cafe.service.CashTransactionWriter.CashTransactionEntry;
import com.artisan.cafe.service.IdempotencyService;
import com.artisan.cafe.service.PayrollService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Bảng lương & Tạm ứng")
public class PayrollController {

    private final PayrollService service;
    private final IdempotencyService idempotency;

    @GetMapping("/api/admin/payrolls")
    @Operation(summary = "Danh sách các kỳ lương")
    public List<PayrollPeriodResponse> listPeriods() {
        return service.listPeriods();
    }

    @PostMapping("/api/admin/payrolls")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Tạo kỳ lương tháng mới")
    public PayrollPeriodResponse createPeriod(@Valid @RequestBody CreatePayrollPeriodRequest request) {
        return service.createPeriod(request);
    }

    @GetMapping("/api/admin/payrolls/{id}")
    @Operation(summary = "Chi tiết kỳ lương và danh sách phiếu lương")
    public PayrollDetailResponse getPeriod(@PathVariable long id) {
        return service.getPeriod(id);
    }

    @PostMapping("/api/admin/payrolls/{id}/calculate")
    @Operation(summary = "Tính bảng lương nháp theo công đã duyệt và phụ cấp")
    public PayrollDetailResponse calculate(@PathVariable long id) {
        return service.calculate(id);
    }

    @PatchMapping("/api/admin/payslips/{id}")
    @Operation(summary = "Sửa thưởng và thuế TNCN trên phiếu lương nháp")
    public PayslipResponse patchPayslip(@PathVariable long id, @Valid @RequestBody PatchPayslipRequest request) {
        return service.patchPayslip(id, request);
    }

    @PostMapping("/api/admin/payrolls/{id}/finalize")
    @Operation(summary = "Chốt bảng lương (chỉ chủ quán)")
    public PayrollDetailResponse finalizePeriod(@PathVariable long id) {
        return service.finalizePeriod(id, CurrentUser.staffId());
    }

    @PostMapping("/api/admin/payrolls/{id}/pay")
    @Operation(summary = "Chi trả toàn bộ kỳ lương đã chốt thành phiếu chi PAYROLL")
    public PayrollDetailResponse payPeriod(@PathVariable long id, @Valid @RequestBody PayPayrollRequest request) {
        return service.payPeriod(id, request);
    }

    @GetMapping("/api/admin/payrolls/{id}/excel")
    @Operation(summary = "Xuất bảng lương ra Excel (.xlsx)")
    public ResponseEntity<byte[]> exportExcel(@PathVariable long id) {
        byte[] content = service.exportExcel(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"payroll-" + id + ".xlsx\"")
                .body(content);
    }

    @PostMapping("/api/admin/employees/{id}/advances")
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    @Operation(summary = "Tạo phiếu chi tạm ứng lương cho nhân viên",
            parameters = @Parameter(name = IdempotencyRequest.HEADER, in = ParameterIn.HEADER, required = true,
                    schema = @Schema(type = "string", format = "uuid")))
    @ApiResponse(responseCode = "201", description = "Phiếu chi tạm ứng đã tạo",
            content = @Content(schema = @Schema(implementation = CashTransactionEntry.class)))
    public ResponseEntity<?> createAdvance(@Parameter(hidden = true) IdempotencyRequest key,
                                          @PathVariable long id,
                                          @Valid @RequestBody CreateAdvanceRequest request) throws Throwable {
        return idempotency.execute(key, service::requireAdvanceAccess,
                () -> ResponseEntity.status(HttpStatus.CREATED).body(service.createAdvance(id, request)));
    }

    @GetMapping("/api/me/payslips")
    @Operation(summary = "Danh sách phiếu lương đã gửi của nhân viên hiện tại")
    public List<PayslipResponse> myPayslips() {
        return service.myPayslips(CurrentUser.staffId());
    }

    @PostMapping("/api/me/payslips/{id}/confirm")
    @Operation(summary = "Nhân viên xác nhận đã kiểm tra phiếu lương đã gửi")
    public PayslipResponse confirmMyPayslip(@PathVariable long id) {
        return service.confirmMyPayslip(CurrentUser.staffId(), id);
    }

    @PostMapping("/api/admin/payrolls/{id}/payslips/send")
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    @Operation(summary = "Gửi tất cả phiếu chưa gửi của kỳ lương đã chốt")
    public SendPayslipsResponse sendPayslips(@PathVariable long id) {
        return service.sendPayslips(id);
    }
}
