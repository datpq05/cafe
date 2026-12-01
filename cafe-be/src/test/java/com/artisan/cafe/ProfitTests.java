package com.artisan.cafe;

import com.artisan.cafe.common.enums.CashDirection;
import com.artisan.cafe.common.enums.CashFund;
import com.artisan.cafe.dto.request.CreateCashTransactionRequest;
import com.artisan.cafe.support.ReportFixtures;
import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProfitTests extends IntegrationTestBase {

    @Test
    void laiLoKhongTinhHaiLanCanhBaoThieuLuongVaXuatExcel() throws Exception {
        String chu = token("chu");
        String quanLy = token("quanly");

        mvc.perform(get("/api/admin/reports/profit").param("month", "2026-04")
                        .header("Authorization", quanLy))
                .andExpect(status().isForbidden());

        long t1Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T1'"));
        long supId = Long.parseLong(ownerValue("""
                INSERT INTO suppliers (name) VALUES ('NCC Sữa P&L')
                ON CONFLICT (name) DO UPDATE SET name = EXCLUDED.name RETURNING id"""));
        long areaId = Long.parseLong(ownerValue(
                "INSERT INTO areas (name) VALUES ('Tầng P&L') ON CONFLICT (name) DO UPDATE SET name = EXCLUDED.name RETURNING id"));
        long tableId = Long.parseLong(ownerValue("""
                INSERT INTO cafe_tables (area_id, code, seats)
                VALUES (%d, 'PL-T1', 4) ON CONFLICT (code) DO UPDATE SET area_id = EXCLUDED.area_id RETURNING id""".formatted(areaId)));
        long varLatteM = Long.parseLong(ownerValue("""
                SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id
                WHERE p.sku = 'A1' AND pv.name = 'M'"""));

        ReportFixtures fx = new ReportFixtures(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
        LocalDate day = LocalDate.of(2026, 4, 15);
        long orderId = fx.createOrder("DINE_IN", tableId, null, t1Id, day);
        fx.addOrderItem(orderId, varLatteM, 2); // 110_000
        fx.confirmOrder(orderId);
        fx.addPayment(orderId, "BANK_QR", 110_000L, null, t1Id);
        fx.completeOrder(orderId);

        // Ghi chi trả NCC (PURCHASE) -> không vào operating; ghi RENT (50_000) -> vào operating; OTHER_INCOME (15_000)
        CreateCashTransactionRequest purchase = new CreateCashTransactionRequest();
        purchase.setFund(CashFund.BANK);
        purchase.setDirection(CashDirection.OUT);
        purchase.setCategoryCode("PURCHASE");
        purchase.setSupplierId(supId);
        purchase.setAmount(400_000L);
        purchase.setNote("Trả NCC tháng 4");

        CreateCashTransactionRequest rent = new CreateCashTransactionRequest();
        rent.setFund(CashFund.BANK);
        rent.setDirection(CashDirection.OUT);
        rent.setCategoryCode("RENT");
        rent.setAmount(50_000L);
        rent.setNote("Thuê mặt bằng tháng 4");

        CreateCashTransactionRequest otherInc = new CreateCashTransactionRequest();
        otherInc.setFund(CashFund.BANK);
        otherInc.setDirection(CashDirection.IN);
        otherInc.setCategoryCode("OTHER_INCOME");
        otherInc.setAmount(15_000L);
        otherInc.setNote("Thu khác tháng 4");

        owner("""
                INSERT INTO cash_transactions (fund, direction, category_id, amount, business_date, supplier_id, note, created_by)
                VALUES ('BANK', 'OUT', (SELECT id FROM expense_categories WHERE code = 'PURCHASE'), 400000, '2026-04-15', %d, 'Trả NCC', %d),
                       ('BANK', 'OUT', (SELECT id FROM expense_categories WHERE code = 'RENT'), 50000, '2026-04-15', NULL, 'Thuê mặt bằng', %d),
                       ('BANK', 'IN', (SELECT id FROM expense_categories WHERE code = 'OTHER_INCOME'), 15000, '2026-04-15', NULL, 'Thu khác', %d)
                """.formatted(supId, t1Id, t1Id, t1Id));

        // Chưa chốt lương tháng 2026-04 -> ghi chú thiếu lương, operating chỉ 50_000 (không tính 400_000 PURCHASE)
        mvc.perform(get("/api/admin/reports/profit").param("month", "2026-04")
                        .header("Authorization", chu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revenue").value(110_000))
                .andExpect(jsonPath("$.operating").value(50_000))
                .andExpect(jsonPath("$.otherIncome").value(15_000))
                .andExpect(jsonPath("$.payroll").value(0))
                .andExpect(jsonPath("$.payrollFinalized").value(false))
                .andExpect(jsonPath("$.note").isNotEmpty())
                .andExpect(jsonPath("$.profitBeforeTax").value(75_000));

        // Tạo kỳ lương 2026-04 và chốt (base_pay = 30_000) + phiếu chi trả lương (PAYROLL 30_000) -> lương chỉ tính 1 lần = 30_000
        long periodId = Long.parseLong(ownerValue(
                "INSERT INTO payroll_periods (period_month) VALUES ('2026-04-01') RETURNING id"));
        owner("INSERT INTO payslips (period_id, employee_id, base_pay) VALUES (%d, %d, 30000)"
                .formatted(periodId, t1Id));
        owner("UPDATE payroll_periods SET status = 'FINALIZED', finalized_by = %d WHERE id = %d"
                .formatted(t1Id, periodId));
        owner("""
                INSERT INTO cash_transactions (fund, direction, category_id, amount, business_date, employee_id, note, created_by)
                VALUES ('BANK', 'OUT', (SELECT id FROM expense_categories WHERE code = 'PAYROLL'), 30000, '2026-04-30', %d, 'Chi lương T4', %d)
                """.formatted(t1Id, t1Id));

        mvc.perform(get("/api/admin/reports/profit").param("month", "2026-04")
                        .header("Authorization", chu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payroll").value(30_000))
                .andExpect(jsonPath("$.operating").value(50_000))
                .andExpect(jsonPath("$.payrollFinalized").value(true))
                .andExpect(jsonPath("$.note").doesNotExist())
                .andExpect(jsonPath("$.profitBeforeTax").value(45_000));

        byte[] xlsx = mvc.perform(get("/api/admin/reports/profit/excel").param("month", "2026-04")
                        .header("Authorization", chu))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            Sheet s = wb.getSheetAt(0);
            assertThat(s.getRow(s.getLastRowNum()).getCell(1).getNumericCellValue()).isEqualTo(45_000L);
        }
    }
}
