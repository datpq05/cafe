package com.artisan.cafe;

import com.artisan.cafe.support.ReportFixtures;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SalesReportTests extends IntegrationTestBase {

    @Test
    void dashboardSoKyCungDoDaiVaTinhTienTheoKenh() throws Exception {
        String chu = token("chu");
        String manager = token("quanly");
        LocalDate today = LocalDate.parse(ownerValue("SELECT business_date()::text"));
        JsonNode before = dashboard(chu, "WEEK");
        JsonNode todayBefore = dashboard(chu, "TODAY");

        long employee = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T1'"));
        long variant = Long.parseLong(ownerValue("""
                SELECT v.id FROM product_variants v JOIN products p ON p.id = v.product_id
                WHERE p.sku = 'A1' AND v.name = 'M'"""));
        long table = Long.parseLong(ownerValue("""
                WITH area AS (INSERT INTO areas (name) VALUES ('Dashboard test') RETURNING id)
                INSERT INTO cafe_tables (area_id, code, seats) SELECT id, 'DASH-T1', 4 FROM area RETURNING id"""));
        ReportFixtures fx = new ReportFixtures(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
        long current = fx.createOrder("DINE_IN", table, null, employee, today.minusDays(6));
        fx.addOrderItem(current, variant, 1);
        long card = fx.addPayment(current, "CARD", 55_000L, null, employee);
        fx.addRefund(card, "BANK_QR", 945L, null, employee, "Hoàn tiền dashboard");
        long previous = fx.createOrder("TAKEAWAY", null, null, employee, today.minusDays(13));
        fx.addOrderItem(previous, variant, 1);
        fx.addPayment(previous, "BANK_QR", 55_000L, null, employee);

        long cancelled = fx.createOrder("TAKEAWAY", null, null, employee, today.minusDays(8));
        fx.addOrderItem(cancelled, variant, 2);
        owner("UPDATE orders SET status = 'CANCELLED', cancel_reason = 'Đơn dashboard' WHERE id = " + cancelled);

        JsonNode week = dashboard(chu, "WEEK");
        assertThat(week.get("from").asString()).isEqualTo(today.minusDays(6).toString());
        assertThat(week.get("to").asString()).isEqualTo(today.toString());
        assertThat(week.get("previousFrom").asString()).isEqualTo(today.minusDays(13).toString());
        assertThat(week.get("previousTo").asString()).isEqualTo(today.minusDays(7).toString());
        long revenue = before.get("revenue").asLong() + 54_055;
        long previousRevenue = before.get("previousRevenue").asLong() + 55_000;
        assertThat(week.get("revenue").asLong()).isEqualTo(revenue);
        assertThat(week.get("previousRevenue").asLong()).isEqualTo(previousRevenue);
        assertThat(week.get("revenueChangePercent").decimalValue()).isEqualByComparingTo(
                BigDecimal.valueOf(revenue - previousRevenue).movePointRight(2)
                        .divide(BigDecimal.valueOf(previousRevenue), 1, RoundingMode.HALF_UP));
        assertThat(week.get("orderCount").asLong()).isEqualTo(before.get("orderCount").asLong() + 1);
        assertThat(week.get("dineInOrders").asLong()).isEqualTo(before.get("dineInOrders").asLong() + 1);
        assertThat(week.get("takeawayOrders").asLong()).isEqualTo(before.get("takeawayOrders").asLong());
        assertThat(week.get("cancelledOrders").asLong()).isEqualTo(before.get("cancelledOrders").asLong() + 1);
        assertThat(week.get("cancelledOrderValue").asLong()).isEqualTo(before.get("cancelledOrderValue").asLong() + 110_000);
        assertThat(paymentRevenue(week, "CARD")).isEqualTo(paymentRevenue(before, "CARD") + 54_055);
        assertThat(paymentRevenue(week, "BANK_QR")).isEqualTo(paymentRevenue(before, "BANK_QR"));
        assertThat(week.get("hourlyOrders").size()).isEqualTo(24);
        JsonNode defaultPeriod = dashboard(manager, null);
        assertThat(defaultPeriod.get("period").asString()).isEqualTo("TODAY");
        assertThat(defaultPeriod.get("revenue").asLong()).isEqualTo(todayBefore.get("revenue").asLong());
        if (todayBefore.get("previousRevenue").asLong() == 0) {
            assertThat(defaultPeriod.get("revenueChangePercent").isNull()).isTrue();
        }
        assertThat(dashboard(chu, "MONTH").get("from").asString()).isEqualTo(today.minusDays(29).toString());
        mvc.perform(get("/api/admin/dashboard").param("period", "WEEK").header("Authorization", manager))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/dashboard").param("period", "YEAR").header("Authorization", chu))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    private JsonNode dashboard(String token, String period) throws Exception {
        var request = get("/api/admin/dashboard").header("Authorization", token);
        if (period != null) {
            request.param("period", period);
        }
        return json.readTree(mvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private static long paymentRevenue(JsonNode dashboard, String method) {
        long total = 0;
        for (JsonNode row : dashboard.get("paymentRevenue")) {
            if (row.get("method").asString().equals(method)) {
                total += row.get("revenue").asLong();
            }
        }
        return total;
    }

    @Test
    void tongQuanDoanhThuTheoSauNhomHoanTienNgayTrongXuatExcelVaPhanNhomMon() throws Exception {
        String chu = token("chu");
        String quanLy = token("quanly");
        String phucVu = token("phucvu");

        long t1Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T1'"));
        long t2Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T2'"));
        long areaId = Long.parseLong(ownerValue(
                "INSERT INTO areas (name) VALUES ('Tầng RF') ON CONFLICT (name) DO UPDATE SET name = EXCLUDED.name RETURNING id"));
        long tableId = Long.parseLong(ownerValue("""
                INSERT INTO cafe_tables (area_id, code, seats)
                VALUES (%d, 'RF-T1', 4)
                ON CONFLICT (code) DO UPDATE SET area_id = EXCLUDED.area_id
                RETURNING id""".formatted(areaId)));

        long catCoffee = Long.parseLong(ownerValue("SELECT id FROM categories WHERE name = 'Cà phê'"));
        long catCake = Long.parseLong(ownerValue("SELECT id FROM categories WHERE name = 'Bánh'"));

        long varLatteM = Long.parseLong(ownerValue("""
                SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id
                WHERE p.sku = 'A1' AND pv.name = 'M'"""));
        long varCakeM = Long.parseLong(ownerValue("""
                SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id
                WHERE p.sku = 'B1' AND pv.name = 'M'"""));
        long pExtra1 = Long.parseLong(ownerValue("""
                INSERT INTO products (category_id, sku, name, status)
                VALUES (%d, 'RF-P3', 'Trà đào', 'ACTIVE')
                ON CONFLICT (sku) DO UPDATE SET name = EXCLUDED.name
                RETURNING id""".formatted(catCoffee)));
        long vExtra1 = Long.parseLong(ownerValue("""
                INSERT INTO product_variants (product_id, name, price, is_active)
                VALUES (%d, 'M', 45000, true)
                ON CONFLICT (product_id, name) DO UPDATE SET price = EXCLUDED.price
                RETURNING id""".formatted(pExtra1)));
        long pExtra2 = Long.parseLong(ownerValue("""
                INSERT INTO products (category_id, sku, name, status)
                VALUES (%d, 'RF-P4', 'Croissant', 'ACTIVE')
                ON CONFLICT (sku) DO UPDATE SET name = EXCLUDED.name
                RETURNING id""".formatted(catCake)));
        long vExtra2 = Long.parseLong(ownerValue("""
                INSERT INTO product_variants (product_id, name, price, is_active)
                VALUES (%d, 'M', 35000, true)
                ON CONFLICT (product_id, name) DO UPDATE SET price = EXCLUDED.price
                RETURNING id""".formatted(pExtra2)));

        ReportFixtures fx = new ReportFixtures(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
        long cashShiftId = fx.openCashShift("POS-RF", t1Id, 1_000_000L);

        LocalDate day1 = LocalDate.of(2026, 2, 10);
        LocalDate emptyDay = LocalDate.of(2026, 2, 11);
        LocalDate day3 = LocalDate.of(2026, 2, 12);

        // Đơn 1 (day1, DINE_IN, CASH): 1 Latte (55k) + 1 Bánh (55k) = 110k, giảm 10k -> 100k, hoàn 20k -> thuần 80k
        long o1 = fx.createOrder("DINE_IN", tableId, null, t1Id, day1);
        fx.addOrderItem(o1, varLatteM, 1);
        fx.addOrderItem(o1, varCakeM, 1);
        fx.applyManualDiscount(o1, 10_000L, t1Id);
        fx.confirmOrder(o1);
        long p1 = fx.addPayment(o1, "CASH", 100_000L, cashShiftId, t1Id);
        fx.addRefund(p1, "CASH", 20_000L, cashShiftId, t1Id, "Hoàn một phần đơn 1");
        fx.completeOrder(o1);

        // Đơn 2 (day3, TAKEAWAY, BANK_QR): 2 Trà đào (90k) + 1 Croissant (35k) = 125k -> thuần 125k
        long o2 = fx.createOrder("TAKEAWAY", null, null, t2Id, day3);
        fx.addOrderItem(o2, vExtra1, 2);
        fx.addOrderItem(o2, vExtra2, 1);
        fx.confirmOrder(o2);
        fx.addPayment(o2, "BANK_QR", 125_000L, null, t2Id);
        fx.completeOrder(o2);

        // Quản lý (không có REPORT_VIEW) vào dashboard được, xem đơn được, nhưng báo cáo doanh thu -> 403
        mvc.perform(get("/api/admin/dashboard").header("Authorization", quanLy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revenue").exists())
                .andExpect(jsonPath("$.profitBeforeTax").doesNotExist());
        mvc.perform(get("/api/admin/orders").header("Authorization", quanLy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
        mvc.perform(get("/api/admin/reports/sales")
                        .param("from", "2026-02-10").param("to", "2026-02-12")
                        .header("Authorization", quanLy))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/dashboard").header("Authorization", phucVu))
                .andExpect(status().isForbidden());

        // Khoảng > 366 ngày -> 400
        mvc.perform(get("/api/admin/reports/sales")
                        .param("from", "2025-01-01").param("to", "2026-02-01")
                        .header("Authorization", chu))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        // Kiểm tra cả 6 groupBy: tổng netRevenue đều = 80_000 + 125_000 = 205_000
        long expectedNet = 205_000L;
        for (String group : List.of("DAY", "MONTH", "CATEGORY", "CHANNEL", "METHOD", "CASHIER")) {
            String body = mvc.perform(get("/api/admin/reports/sales")
                            .param("from", "2026-02-10")
                            .param("to", "2026-02-12")
                            .param("groupBy", group)
                            .header("Authorization", chu))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            JsonNode root = json.readTree(body);
            assertThat(root.get("totalNetRevenue").asLong()).isEqualTo(expectedNet);
            long rowNetSum = 0L;
            for (JsonNode r : root.get("rows")) {
                rowNetSum += r.get("netRevenue").asLong();
            }
            assertThat(rowNetSum).isEqualTo(expectedNet);

            if ("DAY".equals(group)) {
                assertThat(root.get("rows").size()).isEqualTo(3);
                JsonNode emptyRow = root.get("rows").get(1);
                assertThat(emptyRow.get("key").asString()).isEqualTo(emptyDay.toString());
                assertThat(emptyRow.get("netRevenue").asLong()).isEqualTo(0L);
            }
        }

        // Xuất Excel khớp màn hình
        byte[] xlsx = mvc.perform(get("/api/admin/reports/sales/excel")
                        .param("from", "2026-02-10")
                        .param("to", "2026-02-12")
                        .param("groupBy", "DAY")
                        .header("Authorization", chu))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            Sheet sheet = wb.getSheetAt(0);
            assertThat(sheet.getRow(sheet.getLastRowNum()).getCell(6).getNumericCellValue())
                    .isEqualTo(205_000L);
        }

        // Hiệu quả món: có đúng 4 món -> phân đủ quadrant; lọc 1 ngày chỉ 2 món -> không phân nhóm
        String fourProducts = mvc.perform(get("/api/admin/reports/products")
                        .param("from", "2026-02-10").param("to", "2026-02-12")
                        .header("Authorization", chu))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode pRoot = json.readTree(fourProducts);
        assertThat(pRoot.get("rows").size()).isEqualTo(4);
        assertThat(pRoot.get("rows").get(0).get("quadrant").isNull()).isFalse();

        String twoProducts = mvc.perform(get("/api/admin/reports/products")
                        .param("from", "2026-02-10").param("to", "2026-02-10")
                        .header("Authorization", chu))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(twoProducts).get("rows").get(0).get("quadrant").isNull()).isTrue();

        // Báo cáo 12 tháng chạy dưới 3 giây (SC-002)
        long startNanos = System.nanoTime();
        mvc.perform(get("/api/admin/reports/sales")
                        .param("from", "2025-03-01").param("to", "2026-02-28")
                        .param("groupBy", "MONTH")
                        .header("Authorization", chu))
                .andExpect(status().isOk());
        assertThat(Duration.ofNanos(System.nanoTime() - startNanos)).isLessThan(Duration.ofSeconds(3));
    }
}
