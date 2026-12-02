package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.DashboardPeriod;
import com.artisan.cafe.common.enums.SalesGroupBy;
import com.artisan.cafe.dto.response.AdminOrderSummaryResponse;
import com.artisan.cafe.dto.response.CustomerReportResponse;
import com.artisan.cafe.dto.response.DashboardResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.ProductReportResponse;
import com.artisan.cafe.dto.response.SalesReportResponse;
import java.time.LocalDate;

public interface ReportService {

    DashboardResponse dashboard(DashboardPeriod period);

    PageResponse<AdminOrderSummaryResponse> listOrders(LocalDate from, LocalDate to, String channel,
                                                       String status, String paymentStatus, int page, int size);

    SalesReportResponse salesReport(LocalDate from, LocalDate to, SalesGroupBy groupBy);

    ProductReportResponse productReport(LocalDate from, LocalDate to);

    CustomerReportResponse customerReport(LocalDate from, LocalDate to);

    byte[] exportReportExcel(String reportName, LocalDate from, LocalDate to, SalesGroupBy groupBy);
}
