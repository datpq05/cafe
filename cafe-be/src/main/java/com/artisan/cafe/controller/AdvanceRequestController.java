package com.artisan.cafe.controller;

import com.artisan.cafe.common.enums.AdvanceRequestStatus;
import com.artisan.cafe.configuration.IdempotencyRequest;
import com.artisan.cafe.dto.request.ApproveAdvanceRequest;
import com.artisan.cafe.dto.request.RejectAdvanceRequest;
import com.artisan.cafe.dto.request.SubmitAdvanceRequest;
import com.artisan.cafe.dto.response.AdvanceRequestResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.service.AdvanceRequestService;
import com.artisan.cafe.service.IdempotencyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Yêu cầu tạm ứng")
public class AdvanceRequestController {

    private final AdvanceRequestService service;
    private final IdempotencyService idempotency;

    @PostMapping("/api/me/advance-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Gửi yêu cầu tạm ứng của nhân viên hiện tại")
    public AdvanceRequestResponse submit(@Valid @RequestBody SubmitAdvanceRequest request) {
        return service.submit(request);
    }

    @GetMapping("/api/me/advance-requests")
    @Operation(summary = "Danh sách yêu cầu tạm ứng của nhân viên hiện tại")
    public PageResponse<AdvanceRequestResponse> listMine(@RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "20") int size) {
        return service.listMine(page, size);
    }

    @GetMapping("/api/admin/advance-requests")
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    @Operation(summary = "Danh sách yêu cầu tạm ứng của nhân viên")
    public PageResponse<AdvanceRequestResponse> list(@RequestParam(required = false) AdvanceRequestStatus status,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return service.list(status, page, size);
    }

    @PostMapping("/api/admin/advance-requests/{id}/approve")
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    @Operation(summary = "Duyệt yêu cầu và lập phiếu chi tạm ứng",
            parameters = @Parameter(name = IdempotencyRequest.HEADER, in = ParameterIn.HEADER, required = true,
                    schema = @Schema(type = "string", format = "uuid")))
    @ApiResponse(responseCode = "200", description = "Yêu cầu đã duyệt",
            content = @Content(schema = @Schema(implementation = AdvanceRequestResponse.class)))
    public ResponseEntity<?> approve(@Parameter(hidden = true) IdempotencyRequest key, @PathVariable long id,
                                    @Valid @RequestBody ApproveAdvanceRequest request) throws Throwable {
        return idempotency.execute(key, service::requireDecisionAccess,
                () -> ResponseEntity.ok(service.approve(id, request)));
    }

    @PostMapping("/api/admin/advance-requests/{id}/reject")
    @PreAuthorize("hasAuthority('PAYROLL_FINALIZE')")
    @Operation(summary = "Từ chối yêu cầu tạm ứng kèm lý do")
    public AdvanceRequestResponse reject(@PathVariable long id, @Valid @RequestBody RejectAdvanceRequest request) {
        return service.reject(id, request);
    }
}
