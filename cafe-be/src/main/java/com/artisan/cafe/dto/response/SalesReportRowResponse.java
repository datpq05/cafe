package com.artisan.cafe.dto.response;

import lombok.Data;

@Data
public class SalesReportRowResponse {

    private String key;
    private String label;
    private long orderCount;
    private long grossRevenue;
    private long discountAmount;
    private long refundAmount;
    private long netRevenue;
    private long cost;
}
