package com.artisan.cafe.repository;

import com.artisan.cafe.common.enums.PaymentMethod;
import com.artisan.cafe.common.enums.PaymentProvider;
import com.artisan.cafe.dto.response.AdminOrderSummaryResponse;
import com.artisan.cafe.dto.response.CustomerReportResponse.CustomerReportRowResponse;
import com.artisan.cafe.dto.response.DashboardResponse;
import com.artisan.cafe.dto.response.DashboardResponse.HourlyOrderPoint;
import com.artisan.cafe.dto.response.DashboardResponse.PaymentRevenuePoint;
import com.artisan.cafe.dto.response.DashboardResponse.PendingTasksSummary;
import com.artisan.cafe.dto.response.DashboardResponse.TopProductPoint;
import com.artisan.cafe.dto.response.ProductReportRowResponse;
import com.artisan.cafe.dto.response.SalesReportRowResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ReportReader {

    private final JdbcClient jdbc;

    public LocalDate currentBusinessDate() {
        return jdbc.sql("SELECT business_date()").query(LocalDate.class).single();
    }

    public DashboardResponse readDashboard(LocalDate from, LocalDate to, LocalDate previousFrom) {
        DashboardResponse res = jdbc.sql("""
                        SELECT coalesce(sum(net_revenue) FILTER (WHERE business_date >= :fromDate), 0) AS revenue,
                               coalesce(sum(net_revenue) FILTER (WHERE business_date < :fromDate), 0) AS previous_revenue,
                               coalesce(sum(orders) FILTER (WHERE business_date >= :fromDate), 0) AS order_count,
                               coalesce(sum(dine_in_orders) FILTER (WHERE business_date >= :fromDate), 0) AS dine_in_orders,
                               coalesce(sum(takeaway_orders) FILTER (WHERE business_date >= :fromDate), 0) AS takeaway_orders
                        FROM v_daily_sales
                        WHERE business_date BETWEEN :previousFrom AND :toDate""")
                .param("fromDate", from).param("toDate", to).param("previousFrom", previousFrom)
                .query((rs, rowNum) -> {
                    DashboardResponse r = new DashboardResponse();
                    long revenue = rs.getLong("revenue");
                    long orderCount = rs.getLong("order_count");
                    r.setRevenue(revenue);
                    r.setPreviousRevenue(rs.getLong("previous_revenue"));
                    r.setOrderCount(orderCount);
                    r.setDineInOrders(rs.getLong("dine_in_orders"));
                    r.setTakeawayOrders(rs.getLong("takeaway_orders"));
                    // Chia nguyên VND, bỏ phần lẻ như dashboard cũ.
                    r.setAverageOrderValue(orderCount > 0 ? revenue / orderCount : 0L);
                    return r;
                })
                .single();

        jdbc.sql("""
                        SELECT count(*) AS cancelled_orders, coalesce(sum(o.total), 0) AS cancelled_value
                        FROM order_status_history h JOIN orders o ON o.id = h.order_id
                        WHERE h.new_status = 'CANCELLED'
                          AND h.changed_at >= (CAST(:fromDate AS timestamp) AT TIME ZONE 'Asia/Ho_Chi_Minh')
                          AND h.changed_at < (CAST(:endDate AS timestamp) AT TIME ZONE 'Asia/Ho_Chi_Minh')""")
                .param("fromDate", from).param("endDate", to.plusDays(1))
                .query(rs -> {
                    res.setCancelledOrders(rs.getLong("cancelled_orders"));
                    res.setCancelledOrderValue(rs.getLong("cancelled_value"));
                });
        res.setPaymentRevenue(dashboardPaymentRevenue(from, to));

        List<HourlyOrderPoint> hourly = jdbc.sql("""
                        SELECT h.hour, coalesce(sum(v.orders), 0)::bigint AS orders
                        FROM generate_series(0, 23) h(hour)
                        LEFT JOIN v_hourly_orders v
                          ON v.business_date BETWEEN :fromDate AND :toDate AND v.hour = h.hour
                        GROUP BY h.hour
                        ORDER BY h.hour""")
                .param("fromDate", from).param("toDate", to)
                .query((rs, rowNum) -> {
                    HourlyOrderPoint pt = new HourlyOrderPoint();
                    pt.setHour(rs.getInt("hour"));
                    pt.setOrders(rs.getLong("orders"));
                    return pt;
                })
                .list();
        res.setHourlyOrders(hourly);

        List<TopProductPoint> topProducts = jdbc.sql("""
                        SELECT product_id, name, sum(quantity)::bigint AS quantity,
                               sum(gross_sales)::bigint AS gross_sales
                        FROM v_product_performance
                        WHERE business_date BETWEEN :fromDate AND :toDate
                        GROUP BY product_id, name
                        ORDER BY quantity DESC, gross_sales DESC, product_id
                        LIMIT 5""")
                .param("fromDate", from).param("toDate", to)
                .query((rs, rowNum) -> {
                    TopProductPoint pt = new TopProductPoint();
                    pt.setProductId(rs.getLong("product_id"));
                    pt.setProductName(rs.getString("name"));
                    pt.setQuantity(rs.getLong("quantity"));
                    pt.setGrossSales(rs.getLong("gross_sales"));
                    return pt;
                })
                .list();
        res.setTopProducts(topProducts);

        PendingTasksSummary pending = jdbc.sql("""
                        SELECT (SELECT count(*) FROM leave_requests WHERE status = 'REQUESTED') AS leave_requests,
                               (SELECT count(*) FROM shift_swap_requests WHERE status IN ('REQUESTED', 'ACCEPTED')) AS swap_requests,
                               (SELECT count(*) FROM cash_shifts WHERE status = 'CLOSED' AND approved_by IS NULL) AS unapproved_cash_shifts,
                               (SELECT count(*) FROM v_stock_status WHERE stock_state IN ('LOW', 'NEGATIVE')) AS low_stock,
                               (SELECT count(*) FROM v_stock_status WHERE stock_state = 'EXPIRING') AS expiring_stock""")
                .query((rs, rowNum) -> {
                    PendingTasksSummary p = new PendingTasksSummary();
                    p.setLeaveRequests(rs.getLong("leave_requests"));
                    p.setSwapRequests(rs.getLong("swap_requests"));
                    p.setUnapprovedCashShifts(rs.getLong("unapproved_cash_shifts"));
                    p.setLowOrNegativeStock(rs.getLong("low_stock"));
                    p.setExpiringStock(rs.getLong("expiring_stock"));
                    return p;
                })
                .single();
        res.setPendingTasks(pending);
        return res;
    }

    private List<PaymentRevenuePoint> dashboardPaymentRevenue(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT p.method, p.provider, sum(p.amount - coalesce(r.amount, 0)) AS revenue
                        FROM v_order_revenue o JOIN payments p ON p.order_id = o.order_id
                        LEFT JOIN LATERAL (
                            SELECT sum(amount) AS amount FROM payment_refunds WHERE payment_id = p.id
                        ) r ON true
                        WHERE o.business_date BETWEEN :fromDate AND :toDate
                          AND p.status IN ('PAID', 'REFUNDED')
                        GROUP BY p.method, p.provider
                        ORDER BY p.method, p.provider""")
                .param("fromDate", from).param("toDate", to)
                .query((rs, rowNum) -> {
                    PaymentRevenuePoint point = new PaymentRevenuePoint();
                    point.setMethod(PaymentMethod.valueOf(rs.getString("method")));
                    String provider = rs.getString("provider");
                    point.setProvider(provider == null ? null : PaymentProvider.valueOf(provider));
                    point.setRevenue(rs.getLong("revenue"));
                    return point;
                })
                .list();
    }

    public List<AdminOrderSummaryResponse> listOrders(LocalDate from, LocalDate to, String channel,
                                                      String status, String paymentStatus,
                                                      int offset, int limit) {
        return jdbc.sql("""
                        SELECT o.id, o.code, o.business_date, o.channel, o.source, o.status, o.payment_status,
                               o.subtotal, o.discount_amount, o.points_discount, o.total,
                               coalesce(r.refunded, 0)::bigint AS refunded,
                               (o.total - coalesce(r.refunded, 0))::bigint AS net_revenue,
                               e.full_name AS cashier_name, o.created_at
                        FROM orders o
                        LEFT JOIN employees e ON e.id = o.created_by
                        LEFT JOIN (
                            SELECT p.order_id, sum(f.amount) AS refunded
                            FROM payment_refunds f JOIN payments p ON p.id = f.payment_id
                            GROUP BY 1
                        ) r ON r.order_id = o.id
                        WHERE (:fromDate::date IS NULL OR o.business_date >= :fromDate)
                          AND (:toDate::date IS NULL OR o.business_date <= :toDate)
                          AND (:channel::text IS NULL OR o.channel = :channel)
                          AND (:status::text IS NULL OR o.status = :status)
                          AND (:paymentStatus::text IS NULL OR o.payment_status = :paymentStatus)
                        ORDER BY o.created_at DESC, o.id DESC
                        LIMIT :limit OFFSET :offset""")
                .param("fromDate", from)
                .param("toDate", to)
                .param("channel", blankToNull(channel))
                .param("status", blankToNull(status))
                .param("paymentStatus", blankToNull(paymentStatus))
                .param("limit", limit)
                .param("offset", offset)
                .query((rs, rowNum) -> {
                    AdminOrderSummaryResponse r = new AdminOrderSummaryResponse();
                    r.setId(rs.getLong("id"));
                    r.setCode(rs.getString("code"));
                    r.setBusinessDate(rs.getObject("business_date", LocalDate.class));
                    r.setChannel(rs.getString("channel"));
                    r.setSource(rs.getString("source"));
                    r.setStatus(rs.getString("status"));
                    r.setPaymentStatus(rs.getString("payment_status"));
                    r.setSubtotal(rs.getLong("subtotal"));
                    r.setDiscountAmount(rs.getLong("discount_amount"));
                    r.setPointsDiscount(rs.getLong("points_discount"));
                    r.setTotal(rs.getLong("total"));
                    r.setRefunded(rs.getLong("refunded"));
                    r.setNetRevenue(rs.getLong("net_revenue"));
                    r.setCashierName(rs.getString("cashier_name"));
                    r.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
                    return r;
                })
                .list();
    }

    public long countOrders(LocalDate from, LocalDate to, String channel, String status, String paymentStatus) {
        return jdbc.sql("""
                        SELECT count(*)
                        FROM orders o
                        WHERE (:fromDate::date IS NULL OR o.business_date >= :fromDate)
                          AND (:toDate::date IS NULL OR o.business_date <= :toDate)
                          AND (:channel::text IS NULL OR o.channel = :channel)
                          AND (:status::text IS NULL OR o.status = :status)
                          AND (:paymentStatus::text IS NULL OR o.payment_status = :paymentStatus)""")
                .param("fromDate", from)
                .param("toDate", to)
                .param("channel", blankToNull(channel))
                .param("status", blankToNull(status))
                .param("paymentStatus", blankToNull(paymentStatus))
                .query(Long.class)
                .single();
    }

    public SalesReportRowResponse readSalesTotals(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT count(*)::bigint AS order_count,
                               coalesce(sum(subtotal), 0)::bigint AS gross_revenue,
                               coalesce(sum(discount), 0)::bigint AS discount_amount,
                               coalesce(sum(refunded), 0)::bigint AS refund_amount,
                               coalesce(sum(net_revenue), 0)::bigint AS net_revenue,
                               coalesce(sum(cost), 0)::bigint AS cost
                        FROM v_order_revenue
                        WHERE business_date BETWEEN :fromDate AND :toDate""")
                .param("fromDate", from)
                .param("toDate", to)
                .query((rs, rowNum) -> {
                    SalesReportRowResponse row = new SalesReportRowResponse();
                    row.setKey("TOTAL");
                    row.setLabel("Tổng cộng");
                    row.setOrderCount(rs.getLong("order_count"));
                    row.setGrossRevenue(rs.getLong("gross_revenue"));
                    row.setDiscountAmount(rs.getLong("discount_amount"));
                    row.setRefundAmount(rs.getLong("refund_amount"));
                    row.setNetRevenue(rs.getLong("net_revenue"));
                    row.setCost(rs.getLong("cost"));
                    return row;
                })
                .single();
    }

    public List<SalesReportRowResponse> salesByDay(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT to_char(d.day, 'YYYY-MM-DD') AS key,
                               to_char(d.day, 'YYYY-MM-DD') AS label,
                               coalesce(count(v.order_id), 0)::bigint AS order_count,
                               coalesce(sum(v.subtotal), 0)::bigint AS gross_revenue,
                               coalesce(sum(v.discount), 0)::bigint AS discount_amount,
                               coalesce(sum(v.refunded), 0)::bigint AS refund_amount,
                               coalesce(sum(v.net_revenue), 0)::bigint AS net_revenue,
                               coalesce(sum(v.cost), 0)::bigint AS cost
                        FROM generate_series(:fromDate::date, :toDate::date, interval '1 day') AS d(day)
                        LEFT JOIN v_order_revenue v ON v.business_date = d.day::date
                        GROUP BY d.day
                        ORDER BY d.day""")
                .param("fromDate", from)
                .param("toDate", to)
                .query(this::mapSalesRow)
                .list();
    }

    public List<SalesReportRowResponse> salesByMonth(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT to_char(m.month_start, 'YYYY-MM') AS key,
                               to_char(m.month_start, 'YYYY-MM') AS label,
                               coalesce(count(v.order_id), 0)::bigint AS order_count,
                               coalesce(sum(v.subtotal), 0)::bigint AS gross_revenue,
                               coalesce(sum(v.discount), 0)::bigint AS discount_amount,
                               coalesce(sum(v.refunded), 0)::bigint AS refund_amount,
                               coalesce(sum(v.net_revenue), 0)::bigint AS net_revenue,
                               coalesce(sum(v.cost), 0)::bigint AS cost
                        FROM generate_series(
                            date_trunc('month', :fromDate::date),
                            date_trunc('month', :toDate::date),
                            interval '1 month'
                        ) AS m(month_start)
                        LEFT JOIN v_order_revenue v
                          ON date_trunc('month', v.business_date) = m.month_start
                         AND v.business_date BETWEEN :fromDate AND :toDate
                        GROUP BY m.month_start
                        ORDER BY m.month_start""")
                .param("fromDate", from)
                .param("toDate", to)
                .query(this::mapSalesRow)
                .list();
    }

    public List<SalesReportRowResponse> salesByChannel(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT v.channel AS key,
                               CASE v.channel WHEN 'DINE_IN' THEN 'Tại chỗ' ELSE 'Mang đi' END AS label,
                               count(*)::bigint AS order_count,
                               coalesce(sum(v.subtotal), 0)::bigint AS gross_revenue,
                               coalesce(sum(v.discount), 0)::bigint AS discount_amount,
                               coalesce(sum(v.refunded), 0)::bigint AS refund_amount,
                               coalesce(sum(v.net_revenue), 0)::bigint AS net_revenue,
                               coalesce(sum(v.cost), 0)::bigint AS cost
                        FROM v_order_revenue v
                        WHERE v.business_date BETWEEN :fromDate AND :toDate
                        GROUP BY v.channel
                        ORDER BY net_revenue DESC, v.channel""")
                .param("fromDate", from)
                .param("toDate", to)
                .query(this::mapSalesRow)
                .list();
    }

    public List<SalesReportRowResponse> salesByCashier(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT coalesce(e.id::text, 'PUBLIC') AS key,
                               coalesce(e.full_name, 'Khách tự đặt (Web/QR)') AS label,
                               count(*)::bigint AS order_count,
                               coalesce(sum(v.subtotal), 0)::bigint AS gross_revenue,
                               coalesce(sum(v.discount), 0)::bigint AS discount_amount,
                               coalesce(sum(v.refunded), 0)::bigint AS refund_amount,
                               coalesce(sum(v.net_revenue), 0)::bigint AS net_revenue,
                               coalesce(sum(v.cost), 0)::bigint AS cost
                        FROM v_order_revenue v
                        JOIN orders o ON o.id = v.order_id
                        LEFT JOIN employees e ON e.id = o.created_by
                        WHERE v.business_date BETWEEN :fromDate AND :toDate
                        GROUP BY e.id, e.full_name
                        ORDER BY net_revenue DESC, key""")
                .param("fromDate", from)
                .param("toDate", to)
                .query(this::mapSalesRow)
                .list();
    }

    public List<SalesReportRowResponse> salesByMethod(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        WITH paid AS (
                            SELECT p.method, count(DISTINCT p.order_id)::bigint AS order_count,
                                   coalesce(sum(p.amount), 0)::bigint AS paid_amount
                            FROM payments p
                            JOIN orders o ON o.id = p.order_id
                            WHERE p.status IN ('PAID', 'REFUNDED')
                              AND o.business_date BETWEEN :fromDate AND :toDate
                            GROUP BY p.method
                        ),
                        ref AS (
                            SELECT f.method, coalesce(sum(f.amount), 0)::bigint AS refund_amount
                            FROM payment_refunds f
                            JOIN payments p ON p.id = f.payment_id
                            JOIN orders o ON o.id = p.order_id
                            WHERE o.business_date BETWEEN :fromDate AND :toDate
                            GROUP BY f.method
                        ),
                        methods AS (
                            SELECT method FROM paid
                            UNION
                            SELECT method FROM ref
                        )
                        SELECT m.method AS key,
                               m.method AS label,
                               coalesce(p.order_count, 0)::bigint AS order_count,
                               coalesce(p.paid_amount, 0)::bigint AS gross_revenue,
                               0::bigint AS discount_amount,
                               coalesce(r.refund_amount, 0)::bigint AS refund_amount,
                               (coalesce(p.paid_amount, 0) - coalesce(r.refund_amount, 0))::bigint AS net_revenue,
                               0::bigint AS cost
                        FROM methods m
                        LEFT JOIN paid p ON p.method = m.method
                        LEFT JOIN ref r ON r.method = m.method
                        ORDER BY net_revenue DESC, m.method""")
                .param("fromDate", from)
                .param("toDate", to)
                .query(this::mapSalesRow)
                .list();
    }

    public List<SalesReportRowResponse> salesByCategory(LocalDate from, LocalDate to) {
        List<OrderCategorySlice> slices = jdbc.sql("""
                        SELECT v.order_id, v.subtotal AS order_subtotal, v.discount AS order_discount,
                               v.refunded AS order_refunded,
                               c.id AS category_id, c.name AS category_name,
                               sum(i.line_total)::bigint AS line_total,
                               coalesce(sum(i.cost_amount), 0)::bigint AS cost
                        FROM v_order_revenue v
                        JOIN order_items i ON i.order_id = v.order_id AND i.kitchen_status <> 'CANCELLED'
                        JOIN product_variants pv ON pv.id = i.variant_id
                        JOIN products p ON p.id = pv.product_id
                        JOIN categories c ON c.id = p.category_id
                        WHERE v.business_date BETWEEN :fromDate AND :toDate
                        GROUP BY v.order_id, v.subtotal, v.discount, v.refunded, c.id, c.name
                        ORDER BY v.order_id, line_total DESC, c.id""")
                .param("fromDate", from)
                .param("toDate", to)
                .query((rs, rowNum) -> new OrderCategorySlice(
                        rs.getLong("order_id"),
                        rs.getLong("order_subtotal"),
                        rs.getLong("order_discount"),
                        rs.getLong("order_refunded"),
                        rs.getLong("category_id"),
                        rs.getString("category_name"),
                        rs.getLong("line_total"),
                        rs.getLong("cost")))
                .list();

        Map<Long, List<OrderCategorySlice>> byOrder = new LinkedHashMap<>();
        for (OrderCategorySlice s : slices) {
            byOrder.computeIfAbsent(s.orderId, k -> new ArrayList<>()).add(s);
        }

        Map<Long, SalesReportRowResponse> byCategory = new HashMap<>();
        for (List<OrderCategorySlice> orderSlices : byOrder.values()) {
            long orderSubtotal = orderSlices.getFirst().orderSubtotal;
            long orderDiscount = orderSlices.getFirst().orderDiscount;
            long orderRefund = orderSlices.getFirst().orderRefunded;

            long[] discounts = allocate(orderSlices, orderSubtotal, orderDiscount);
            long[] refunds = allocate(orderSlices, orderSubtotal, orderRefund);

            for (int i = 0; i < orderSlices.size(); i++) {
                OrderCategorySlice s = orderSlices.get(i);
                SalesReportRowResponse agg = byCategory.computeIfAbsent(s.categoryId, id -> {
                    SalesReportRowResponse r = new SalesReportRowResponse();
                    r.setKey(String.valueOf(s.categoryId));
                    r.setLabel(s.categoryName);
                    return r;
                });
                agg.setOrderCount(agg.getOrderCount() + 1);
                agg.setGrossRevenue(agg.getGrossRevenue() + s.lineTotal);
                agg.setDiscountAmount(agg.getDiscountAmount() + discounts[i]);
                agg.setRefundAmount(agg.getRefundAmount() + refunds[i]);
                agg.setNetRevenue(agg.getNetRevenue() + (s.lineTotal - discounts[i] - refunds[i]));
                agg.setCost(agg.getCost() + s.cost);
            }
        }

        List<SalesReportRowResponse> rows = new ArrayList<>(byCategory.values());
        rows.sort((a, b) -> Long.compare(b.getNetRevenue(), a.getNetRevenue()));
        return rows;
    }

    public List<ProductReportRowResponse> productPerformance(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT pr.id AS product_id,
                               pr.name AS product_name,
                               c.name AS category_name,
                               coalesce(sum(i.quantity), 0)::bigint AS qty_sold,
                               coalesce(sum(i.line_total), 0)::bigint AS gross_revenue,
                               coalesce(sum(i.cost_amount), 0)::bigint AS cost
                        FROM order_items i
                        JOIN orders o ON o.id = i.order_id
                        JOIN product_variants pv ON pv.id = i.variant_id
                        JOIN products pr ON pr.id = pv.product_id
                        JOIN categories c ON c.id = pr.category_id
                        WHERE o.payment_status IN ('PAID', 'REFUNDED')
                          AND i.kitchen_status <> 'CANCELLED'
                          AND o.business_date BETWEEN :fromDate AND :toDate
                        GROUP BY pr.id, pr.name, c.name
                        ORDER BY qty_sold DESC, gross_revenue DESC, pr.id""")
                .param("fromDate", from)
                .param("toDate", to)
                .query((rs, rowNum) -> {
                    ProductReportRowResponse r = new ProductReportRowResponse();
                    long gross = rs.getLong("gross_revenue");
                    long cost = rs.getLong("cost");
                    long profit = gross - cost;
                    r.setProductId(rs.getLong("product_id"));
                    r.setProductName(rs.getString("product_name"));
                    r.setCategoryName(rs.getString("category_name"));
                    r.setQtySold(rs.getLong("qty_sold"));
                    r.setGrossRevenue(gross);
                    r.setCost(cost);
                    r.setProfit(profit);
                    BigDecimal marginPct = gross > 0
                            ? BigDecimal.valueOf(profit).multiply(BigDecimal.valueOf(100))
                                    .divide(BigDecimal.valueOf(gross), 2, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                    r.setMarginPercent(marginPct);
                    return r;
                })
                .list();
    }

    public List<CustomerReportRowResponse> customerReport(LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT c.id AS customer_id,
                               c.full_name,
                               c.phone,
                               coalesce((
                                   SELECT t.name FROM membership_tiers t
                                   WHERE t.min_spent <= c.total_spent
                                   ORDER BY t.min_spent DESC LIMIT 1
                               ), 'Đồng') AS tier_name,
                               count(v.order_id)::bigint AS order_count,
                               c.total_spent,
                               coalesce(sum(v.net_revenue), 0)::bigint AS period_spent,
                               c.points_balance,
                               max(o.created_at) AS last_order_at
                        FROM customers c
                        LEFT JOIN orders o ON o.customer_id = c.id
                          AND (:fromDate::date IS NULL OR o.business_date >= :fromDate)
                          AND (:toDate::date IS NULL OR o.business_date <= :toDate)
                        LEFT JOIN v_order_revenue v ON v.order_id = o.id
                        WHERE c.is_active
                        GROUP BY c.id, c.full_name, c.phone, c.total_spent, c.points_balance
                        ORDER BY period_spent DESC, c.total_spent DESC, c.id""")
                .param("fromDate", from)
                .param("toDate", to)
                .query((rs, rowNum) -> {
                    CustomerReportRowResponse r = new CustomerReportRowResponse();
                    r.setCustomerId(rs.getLong("customer_id"));
                    r.setFullName(rs.getString("full_name"));
                    r.setPhone(rs.getString("phone"));
                    r.setTierName(rs.getString("tier_name"));
                    r.setOrderCount(rs.getLong("order_count"));
                    r.setTotalSpent(rs.getLong("total_spent"));
                    r.setPeriodSpent(rs.getLong("period_spent"));
                    r.setPointsBalance(rs.getLong("points_balance"));
                    r.setLastOrderAt(rs.getObject("last_order_at", OffsetDateTime.class));
                    return r;
                })
                .list();
    }

    private SalesReportRowResponse mapSalesRow(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        SalesReportRowResponse row = new SalesReportRowResponse();
        row.setKey(rs.getString("key"));
        row.setLabel(rs.getString("label"));
        row.setOrderCount(rs.getLong("order_count"));
        row.setGrossRevenue(rs.getLong("gross_revenue"));
        row.setDiscountAmount(rs.getLong("discount_amount"));
        row.setRefundAmount(rs.getLong("refund_amount"));
        row.setNetRevenue(rs.getLong("net_revenue"));
        row.setCost(rs.getLong("cost"));
        return row;
    }

    /** Chia tỷ lệ số tiền của đơn theo line_total từng danh mục, phần dư làm tròn dồn vào dòng lớn nhất. */
    private static long[] allocate(List<OrderCategorySlice> slices, long subtotal, long amountToAllocate) {
        long[] out = new long[slices.size()];
        if (subtotal <= 0 || amountToAllocate == 0 || slices.isEmpty()) {
            return out;
        }
        long allocated = 0L;
        int largestIdx = 0;
        for (int i = 0; i < slices.size(); i++) {
            OrderCategorySlice s = slices.get(i);
            if (s.lineTotal > slices.get(largestIdx).lineTotal) {
                largestIdx = i;
            }
            long part = BigDecimal.valueOf(amountToAllocate)
                    .multiply(BigDecimal.valueOf(s.lineTotal))
                    .divide(BigDecimal.valueOf(subtotal), 0, RoundingMode.HALF_UP)
                    .longValue();
            out[i] = part;
            allocated += part;
        }
        out[largestIdx] += (amountToAllocate - allocated);
        return out;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static final class OrderCategorySlice {
        final long orderId;
        final long orderSubtotal;
        final long orderDiscount;
        final long orderRefunded;
        final long categoryId;
        final String categoryName;
        final long lineTotal;
        final long cost;

        OrderCategorySlice(long orderId, long orderSubtotal, long orderDiscount, long orderRefunded,
                           long categoryId, String categoryName, long lineTotal, long cost) {
            this.orderId = orderId;
            this.orderSubtotal = orderSubtotal;
            this.orderDiscount = orderDiscount;
            this.orderRefunded = orderRefunded;
            this.categoryId = categoryId;
            this.categoryName = categoryName;
            this.lineTotal = lineTotal;
            this.cost = cost;
        }
    }
}
