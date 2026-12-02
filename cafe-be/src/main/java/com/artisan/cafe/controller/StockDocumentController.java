package com.artisan.cafe.controller;

import com.artisan.cafe.common.enums.StockDocumentKind;
import com.artisan.cafe.common.enums.StockDocumentStatus;
import com.artisan.cafe.configuration.IdempotencyRequest;
import com.artisan.cafe.dto.request.PostStockDocumentRequest;
import com.artisan.cafe.dto.request.StockDocumentRequest;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.StockDocumentResponse;
import com.artisan.cafe.dto.response.StockDocumentSummaryResponse;
import com.artisan.cafe.dto.response.WasteReportResponse;
import com.artisan.cafe.service.IdempotencyService;
import com.artisan.cafe.service.StockDocumentService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class StockDocumentController {

    private final StockDocumentService service;
    private final IdempotencyService idempotency;

    @GetMapping("/stock-documents")
    public PageResponse<StockDocumentSummaryResponse> list(@RequestParam(required = false) StockDocumentKind kind,
                                                           @RequestParam(required = false) StockDocumentStatus status,
                                                           @RequestParam(required = false)
                                                           @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                           @RequestParam(required = false)
                                                           @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                           @RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        return service.list(kind, status, from, to, page, size);
    }

    @GetMapping("/stock-documents/{id}")
    @Operation(summary = "Chi tiết phiếu kho; chỉ hiện tồn hệ thống và tỷ lệ hao hụt sau khi gửi kiểm kho")
    public StockDocumentResponse get(@PathVariable long id) {
        return service.get(id);
    }

    /** Bắt buộc Idempotency-Key. */
    @PostMapping("/stock-documents")
    public ResponseEntity<?> create(IdempotencyRequest key, @Valid @RequestBody StockDocumentRequest request)
            throws Throwable {
        return idempotency.execute(key, service::requireCreateAccess,
                () -> ResponseEntity.status(HttpStatus.CREATED).body(service.create(request)));
    }

    @PutMapping("/stock-documents/{id}")
    @Operation(summary = "Sửa phiếu kho; phiếu COUNT chỉ sửa được khi còn DRAFT")
    public StockDocumentResponse update(@PathVariable long id, @Valid @RequestBody StockDocumentRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/stock-documents/{id}/submit")
    public StockDocumentResponse submit(@PathVariable long id) {
        return service.submit(id);
    }

    /** Bắt buộc Idempotency-Key. */
    @PostMapping("/stock-documents/{id}/post")
    public ResponseEntity<?> post(IdempotencyRequest key, @PathVariable long id,
                                  @Valid @RequestBody(required = false) PostStockDocumentRequest request)
            throws Throwable {
        return idempotency.execute(key, service::requireManage,
                () -> ResponseEntity.ok(service.post(id, request)));
    }

    @PostMapping("/stock-documents/{id}/cancel")
    public StockDocumentResponse cancel(@PathVariable long id) {
        return service.cancel(id);
    }

    @GetMapping("/stock/waste-report")
    public List<WasteReportResponse> wasteReport(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return service.wasteReport(month);
    }
}
