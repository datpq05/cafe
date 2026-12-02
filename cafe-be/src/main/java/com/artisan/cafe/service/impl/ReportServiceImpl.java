package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.DashboardPeriod;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.SalesGroupBy;
import com.artisan.cafe.dto.response.AdminOrderSummaryResponse;
import com.artisan.cafe.dto.response.CustomerReportResponse;
import com.artisan.cafe.dto.response.CustomerReportResponse.CustomerReportRowResponse;
import com.artisan.cafe.dto.response.DashboardResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.ProductReportResponse;
import com.artisan.cafe.dto.response.ProductReportRowResponse;
import com.artisan.cafe.dto.response.SalesReportResponse;
import com.artisan.cafe.dto.response.SalesReportRowResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.repository.ReportReader;
import com.artisan.cafe.service.ReportService;
import com.artisan.cafe.utils.ExcelWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportServiceImpl implements ReportService {

    private static final long MAX_RANGE_DAYS = 366L;

    private final ReportReader reader;

    @Override
    @PreAuthorize("hasAuthority('REPORT_VIEW') or (hasAuthority('SHIFT_MANAGE') "
            + "and #period == T(com.artisan.cafe.common.enums.DashboardPeriod).TODAY)")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DashboardResponse dashboard(DashboardPeriod period) {
        LocalDate today = reader.currentBusinessDate();
        LocalDate from = today.minusDays(period.getDays() - 1L);
        LocalDate previousFrom = from.minusDays(period.getDays());
        DashboardResponse response = reader.readDashboard(from, today, previousFrom);
        response.setPeriod(period);
        response.setBusinessDate(today);
        response.setFrom(from);
        response.setTo(today);
        response.setPreviousFrom(previousFrom);
        response.setPreviousTo(from.minusDays(1));
        long previousRevenue = response.getPreviousRevenue();
        if (previousRevenue != 0) {
            // Một chữ số thập phân HALF_UP; khi kỳ trước bằng 0, phần trăm không xác định (null).
            BigDecimal previous = BigDecimal.valueOf(previousRevenue);
            response.setRevenueChangePercent(BigDecimal.valueOf(response.getRevenue()).subtract(previous)
                    .movePointRight(2).divide(previous, 1, RoundingMode.HALF_UP));
        }
        return response;
    }

    @Override
    public PageResponse<AdminOrderSummaryResponse> listOrders(LocalDate from, LocalDate to, String channel,
                                                              String status, String paymentStatus, int page, int size) {
        if (from != null && to != null) {
            validateRange(from, to);
        }
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<AdminOrderSummaryResponse> items = reader.listOrders(
                from, to, channel, status, paymentStatus, safePage * safeSize, safeSize);
        long total = reader.countOrders(from, to, channel, status, paymentStatus);
        return new PageResponse<>(items, safePage, safeSize, total);
    }

    @Override
    public SalesReportResponse salesReport(LocalDate from, LocalDate to, SalesGroupBy groupBy) {
        LocalDate effectiveTo = to != null ? to : LocalDate.now();
        LocalDate effectiveFrom = from != null ? from : effectiveTo.minusDays(6);
        validateRange(effectiveFrom, effectiveTo);
        SalesGroupBy effectiveGroup = groupBy != null ? groupBy : SalesGroupBy.DAY;

        List<SalesReportRowResponse> rows = switch (effectiveGroup) {
            case DAY -> reader.salesByDay(effectiveFrom, effectiveTo);
            case MONTH -> reader.salesByMonth(effectiveFrom, effectiveTo);
            case CATEGORY -> reader.salesByCategory(effectiveFrom, effectiveTo);
            case CHANNEL -> reader.salesByChannel(effectiveFrom, effectiveTo);
            case METHOD -> reader.salesByMethod(effectiveFrom, effectiveTo);
            case CASHIER -> reader.salesByCashier(effectiveFrom, effectiveTo);
        };
        SalesReportRowResponse totals = reader.readSalesTotals(effectiveFrom, effectiveTo);

        SalesReportResponse res = new SalesReportResponse();
        res.setFrom(effectiveFrom);
        res.setTo(effectiveTo);
        res.setGroupBy(effectiveGroup);
        res.setTotalOrders(totals.getOrderCount());
        res.setTotalGrossRevenue(totals.getGrossRevenue());
        res.setTotalDiscountAmount(totals.getDiscountAmount());
        res.setTotalRefundAmount(totals.getRefundAmount());
        res.setTotalNetRevenue(totals.getNetRevenue());
        res.setTotalCost(totals.getCost());
        res.setRows(rows);
        return res;
    }

    @Override
    public ProductReportResponse productReport(LocalDate from, LocalDate to) {
        LocalDate effectiveTo = to != null ? to : LocalDate.now();
        LocalDate effectiveFrom = from != null ? from : effectiveTo.minusDays(29);
        validateRange(effectiveFrom, effectiveTo);

        List<ProductReportRowResponse> rows = reader.productPerformance(effectiveFrom, effectiveTo);
        ProductReportResponse res = new ProductReportResponse();
        res.setFrom(effectiveFrom);
        res.setTo(effectiveTo);
        res.setRows(rows);

        if (rows.size() >= 4) {
            List<BigDecimal> qtys = rows.stream()
                    .map(r -> BigDecimal.valueOf(r.getQtySold()))
                    .sorted()
                    .toList();
            List<BigDecimal> margins = rows.stream()
                    .map(ProductReportRowResponse::getMarginPercent)
                    .sorted(Comparator.naturalOrder())
                    .toList();
            BigDecimal medianQty = median(qtys);
            BigDecimal medianMargin = median(margins);
            res.setMedianQty(medianQty);
            res.setMedianMarginPercent(medianMargin);
            for (ProductReportRowResponse row : rows) {
                boolean highQty = BigDecimal.valueOf(row.getQtySold()).compareTo(medianQty) >= 0;
                boolean highMargin = row.getMarginPercent().compareTo(medianMargin) >= 0;
                if (highQty && highMargin) {
                    row.setQuadrant("STAR");
                } else if (!highQty && highMargin) {
                    row.setQuadrant("PUZZLE");
                } else if (highQty) {
                    row.setQuadrant("PLOWHORSE");
                } else {
                    row.setQuadrant("DOG");
                }
            }
        }
        return res;
    }

    @Override
    public CustomerReportResponse customerReport(LocalDate from, LocalDate to) {
        if (from != null && to != null) {
            validateRange(from, to);
        }
        List<CustomerReportRowResponse> rows = reader.customerReport(from, to);
        CustomerReportResponse res = new CustomerReportResponse();
        res.setTotalCustomers(rows.size());
        res.setReturningCustomers(rows.stream().filter(r -> r.getOrderCount() >= 2).count());
        res.setTotalPointsBalance(rows.stream().mapToLong(CustomerReportRowResponse::getPointsBalance).sum());
        res.setRows(rows);
        return res;
    }

    @Override
    public byte[] exportReportExcel(String reportName, LocalDate from, LocalDate to, SalesGroupBy groupBy) {
        String key = reportName == null ? "" : reportName.trim().toLowerCase();
        return switch (key) {
            case "sales" -> exportSales(from, to, groupBy);
            case "products" -> exportProducts(from, to);
            case "customers" -> exportCustomers(from, to);
            default -> throw new AppException(ErrorCode.INVALID_INPUT, "Tên báo cáo không hợp lệ: " + reportName);
        };
    }

    private byte[] exportSales(LocalDate from, LocalDate to, SalesGroupBy groupBy) {
        SalesReportResponse r = salesReport(from, to, groupBy);
        List<String> headers = List.of("Mã", "Nhóm", "Số đơn", "Doanh thu gốc", "Giảm giá", "Hoàn tiền", "Doanh thu thuần", "Giá vốn");
        List<List<Object>> rows = new ArrayList<>();
        for (SalesReportRowResponse row : r.getRows()) {
            rows.add(List.of(
                    row.getKey(), row.getLabel(), row.getOrderCount(),
                    row.getGrossRevenue(), row.getDiscountAmount(),
                    row.getRefundAmount(), row.getNetRevenue(), row.getCost()));
        }
        rows.add(List.of(
                "TOTAL", "Tổng cộng", r.getTotalOrders(),
                r.getTotalGrossRevenue(), r.getTotalDiscountAmount(),
                r.getTotalRefundAmount(), r.getTotalNetRevenue(), r.getTotalCost()));
        return ExcelWriter.writeTable("DoanhThu", headers, rows);
    }

    private byte[] exportProducts(LocalDate from, LocalDate to) {
        ProductReportResponse r = productReport(from, to);
        List<String> headers = List.of("Món", "Danh mục", "Số lượng", "Doanh thu", "Giá vốn", "Lãi gộp", "Tỷ lệ lãi (%)", "Nhóm");
        List<List<Object>> rows = new ArrayList<>();
        for (ProductReportRowResponse row : r.getRows()) {
            rows.add(List.of(
                    row.getProductName(), row.getCategoryName(), row.getQtySold(),
                    row.getGrossRevenue(), row.getCost(), row.getProfit(),
                    row.getMarginPercent(), row.getQuadrant() == null ? "" : row.getQuadrant()));
        }
        return ExcelWriter.writeTable("HieuQuaMon", headers, rows);
    }

    private byte[] exportCustomers(LocalDate from, LocalDate to) {
        CustomerReportResponse r = customerReport(from, to);
        List<String> headers = List.of("Khách hàng", "SĐT", "Hạng", "Số đơn kỳ", "Chi tiêu kỳ", "Tổng chi tiêu", "Điểm");
        List<List<Object>> rows = new ArrayList<>();
        for (CustomerReportRowResponse row : r.getRows()) {
            rows.add(List.of(
                    row.getFullName(),
                    row.getPhone() == null ? "" : row.getPhone(),
                    row.getTierName(),
                    row.getOrderCount(),
                    row.getPeriodSpent(),
                    row.getTotalSpent(),
                    row.getPointsBalance()));
        }
        return ExcelWriter.writeTable("KhachHang", headers, rows);
    }

    private static BigDecimal median(List<BigDecimal> sorted) {
        int n = sorted.size();
        if (n % 2 == 1) {
            return sorted.get(n / 2).setScale(2, RoundingMode.HALF_UP);
        }
        return sorted.get(n / 2 - 1).add(sorted.get(n / 2))
                .divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Ngày bắt đầu không được sau ngày kết thúc");
        }
        if (ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Khoảng ngày không được vượt quá 366 ngày");
        }
    }
}
