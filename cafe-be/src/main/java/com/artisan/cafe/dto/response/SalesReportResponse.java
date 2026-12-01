package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.SalesGroupBy;
import java.time.LocalDate;
import java.util.List;
import lombok.Data;

@Data
public class SalesReportResponse {

    private LocalDate from;
    private LocalDate to;
    private SalesGroupBy groupBy;
    private long totalOrders;
    private long totalGrossRevenue;
    private long totalDiscountAmount;
    private long totalRefundAmount;
    private long totalNetRevenue;
    private long totalCost;
    private List<SalesReportRowResponse> rows;
}
