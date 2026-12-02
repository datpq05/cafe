package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.DashboardPeriod;
import com.artisan.cafe.common.enums.PaymentMethod;
import com.artisan.cafe.common.enums.PaymentProvider;
import java.math.BigDecimal;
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
    private DashboardPeriod period;
    private LocalDate from;
    private LocalDate to;
    private LocalDate previousFrom;
    private LocalDate previousTo;
    private long previousRevenue;
    private BigDecimal revenueChangePercent;
    private long cancelledOrders;
    private long cancelledOrderValue;
    private List<PaymentRevenuePoint> paymentRevenue;
    private List<HourlyOrderPoint> hourlyOrders;
    private List<TopProductPoint> topProducts;
    private PendingTasksSummary pendingTasks;

    @Data
    public static class HourlyOrderPoint {
        private int hour;
        private long orders;
    }

    @Data
    public static class PaymentRevenuePoint {
        private PaymentMethod method;
        private PaymentProvider provider;
        private long revenue;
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
