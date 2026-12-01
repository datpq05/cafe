package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import java.util.List;
import lombok.Data;

@Data
public class CustomerReportResponse {

    private long totalCustomers;
    private long returningCustomers;
    private long totalPointsBalance;
    private List<CustomerReportRowResponse> rows;

    @Data
    public static class CustomerReportRowResponse {
        private long customerId;
        private String fullName;
        private String phone;
        private String tierName;
        private long orderCount;
        private long totalSpent;
        private long periodSpent;
        private long pointsBalance;
        private OffsetDateTime lastOrderAt;
    }
}
