package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import java.util.List;
import lombok.Data;

@Data
public class DashboardResponse {

    private LocalDate businessDate;
    private long revenue;
    private long orderCount;
    private long dineInOrders;
    private long takeawayOrders;
    private long averageOrderValue;
    private List<HourlyOrderPoint> hourlyOrders;
    private List<TopProductPoint> topProducts;
    private PendingTasksSummary pendingTasks;

    @Data
    public static class HourlyOrderPoint {
        private int hour;
        private long orders;
    }

    @Data
    public static class TopProductPoint {
        private long productId;
        private String productName;
        private long quantity;
        private long grossSales;
    }

    @Data
    public static class PendingTasksSummary {
        private long leaveRequests;
        private long swapRequests;
        private long unapprovedCashShifts;
        private long lowOrNegativeStock;
        private long expiringStock;
    }
}
