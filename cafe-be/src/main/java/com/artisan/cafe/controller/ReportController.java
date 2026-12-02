package com.artisan.cafe.controller;

import com.artisan.cafe.common.enums.DashboardPeriod;
import com.artisan.cafe.common.enums.SalesGroupBy;
import com.artisan.cafe.dto.response.AdminOrderSummaryResponse;
import com.artisan.cafe.dto.response.CustomerReportResponse;
import com.artisan.cafe.dto.response.DashboardResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.ProductReportResponse;
import com.artisan.cafe.dto.response.SalesReportResponse;
import com.artisan.cafe.service.FinanceService;
import com.artisan.cafe.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import java.time.LocalDate;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class ReportController {

    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ReportService service;
    private final FinanceService financeService;

    @GetMapping("/dashboard")
    @Operation(summary = "Tổng quan bán hàng và so sánh với kỳ liền trước")
    public DashboardResponse dashboard(
            @Parameter(description = "1, 7 hoặc 30 ngày đến hôm nay; WEEK và MONTH yêu cầu REPORT_VIEW")
            @RequestParam(defaultValue = "TODAY") DashboardPeriod period) {
        return service.dashboard(period);
    }

    @GetMapping("/orders")
    public PageResponse<AdminOrderSummaryResponse> listOrders(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String channel,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.listOrders(from, to, channel, status, paymentStatus, page, size);
    }

    @GetMapping("/reports/sales")
    public SalesReportResponse sales(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "DAY") String groupBy) {
        return service.salesReport(from, to, parseGroupBy(groupBy));
    }

    @GetMapping("/reports/products")
    public ProductReportResponse products(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.productReport(from, to);
    }

    @GetMapping("/reports/customers")
    public CustomerReportResponse customers(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.customerReport(from, to);
    }

    @GetMapping("/reports/{name}/excel")
    public ResponseEntity<byte[]> exportExcel(
            @PathVariable String name,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "DAY") String groupBy,
            @RequestParam(required = false) String month) {
        byte[] bytes = "profit".equalsIgnoreCase(name)
                ? financeService.exportProfitExcel(month == null || month.isBlank() ? null : YearMonth.parse(month.trim()))
                : service.exportReportExcel(name, from, to, parseGroupBy(groupBy));
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"report-" + name + ".xlsx\"")
                .body(bytes);
    }

    private static SalesGroupBy parseGroupBy(String raw) {
        try {
            return SalesGroupBy.valueOf(raw.trim().toUpperCase());
        } catch (RuntimeException e) {
            throw new com.artisan.cafe.exception.AppException(
                    com.artisan.cafe.common.enums.ErrorCode.INVALID_INPUT,
                    "groupBy không hợp lệ: " + raw);
        }
    }
}
