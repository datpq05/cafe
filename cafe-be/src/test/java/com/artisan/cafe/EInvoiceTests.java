package com.artisan.cafe;

import com.artisan.cafe.service.EInvoiceService;
import com.artisan.cafe.support.ReportFixtures;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EInvoiceTests extends IntegrationTestBase {

    @Autowired
    EInvoiceService eInvoiceService;

    @Test
    void hoaDonDienTuMoPhongLoiMaSoThueGuiLaiVaDieuChinh() throws Exception {
        String chu = token("chu");
        String quanLy = token("quanly");
        String phucVu = token("phucvu");

        long t1Id = Long.parseLong(ownerValue("SELECT id FROM employees WHERE code = 'T1'"));
        long areaId = Long.parseLong(ownerValue(
                "INSERT INTO areas (name) VALUES ('Tầng EI') ON CONFLICT (name) DO UPDATE SET name = EXCLUDED.name RETURNING id"));
        long tableId = Long.parseLong(ownerValue("""
                INSERT INTO cafe_tables (area_id, code, seats)
                VALUES (%d, 'EI-T1', 4) ON CONFLICT (code) DO UPDATE SET area_id = EXCLUDED.area_id RETURNING id""".formatted(areaId)));
        long varLatteM = Long.parseLong(ownerValue("""
                SELECT pv.id FROM product_variants pv JOIN products p ON p.id = pv.product_id
                WHERE p.sku = 'A1' AND pv.name = 'M'"""));

        ReportFixtures fx = new ReportFixtures(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());

        // Đơn chưa trả tiền -> không lập được hóa đơn
        long unpaidOrder = fx.createOrder("DINE_IN", tableId, null, t1Id, LocalDate.now());
        fx.addOrderItem(unpaidOrder, varLatteM, 1);
        mvc.perform(post("/api/pos/orders/" + unpaidOrder + "/einvoice")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_REQUIRED"));

        // Phục vụ (không có ORDER_PAYMENT) -> 403; quản lý (không có REPORT_VIEW) -> 403 ở admin
        mvc.perform(post("/api/pos/orders/" + unpaidOrder + "/einvoice")
                        .header("Authorization", phucVu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/einvoices").header("Authorization", quanLy))
                .andExpect(status().isForbidden());

        // Đơn đã trả 55k qua BANK_QR; thu ngân yêu cầu xuất với MST sai (9 số) -> PENDING -> ERROR -> sửa MST 10 số -> retry -> ISSUED
        long paidOrder = fx.createOrder("TAKEAWAY", null, null, t1Id, LocalDate.now());
        fx.addOrderItem(paidOrder, varLatteM, 1);
        fx.confirmOrder(paidOrder);
        fx.addPayment(paidOrder, "BANK_QR", 55_000L, null, t1Id);
        fx.completeOrder(paidOrder);

        String created = mvc.perform(post("/api/pos/orders/" + paidOrder + "/einvoice")
                        .header("Authorization", quanLy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buyerName":"Công ty ABC","buyerTaxCode":"123456789","buyerEmail":"kt@abc.vn"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.simulated").value(true))
                .andExpect(jsonPath("$.label").value("Mô phỏng"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.amount").value(55_000))
                .andReturn().getResponse().getContentAsString();
        long invId = json.readTree(created).get("id").asLong();

        // Tác vụ phát hành chuyển PENDING -> ERROR do MST sai
        eInvoiceService.processPending();
        mvc.perform(get("/api/admin/einvoices").param("orderId", String.valueOf(paidOrder))
                        .header("Authorization", chu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].status").value("ERROR"))
                .andExpect(jsonPath("$.items[0].label").value("Mô phỏng"));

        // Sửa MST 10 số và retry -> PENDING -> processPending() -> ISSUED
        mvc.perform(post("/api/admin/einvoices/" + invId + "/retry")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buyerTaxCode":"0101234567"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));

        eInvoiceService.processPending();
        String listAfterIssue = mvc.perform(get("/api/admin/einvoices").param("orderId", String.valueOf(paidOrder))
                        .header("Authorization", chu))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].status").value("ISSUED"))
                .andReturn().getResponse().getContentAsString();
        String invoiceNo = json.readTree(listAfterIssue).get("items").get(0).get("invoiceNumber").asString();
        assertThat(invoiceNo).startsWith("MP");

        // Đã ISSUED không retry được (409), nhưng lập điều chỉnh được -> bản gốc thành ADJUSTED, bản mới PENDING -> ISSUED
        mvc.perform(post("/api/admin/einvoices/" + invId + "/retry")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EINVOICE_INVALID_STATE"));

        String adjusted = mvc.perform(post("/api/admin/einvoices/" + invId + "/adjust")
                        .header("Authorization", chu)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buyerName":"Công ty ABC (Điều chỉnh)"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.adjustsId").value(invId))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.label").value("Mô phỏng"))
                .andReturn().getResponse().getContentAsString();
        long adjId = json.readTree(adjusted).get("id").asLong();

        eInvoiceService.processPending();
        String afterAdjust = mvc.perform(get("/api/admin/einvoices").param("orderId", String.valueOf(paidOrder))
                        .header("Authorization", chu))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode arr = json.readTree(afterAdjust).get("items");
        assertThat(arr.size()).isEqualTo(2);
        assertThat(arr.get(0).get("id").asLong()).isEqualTo(adjId);
        assertThat(arr.get(0).get("status").asString()).isEqualTo("ISSUED");
        assertThat(arr.get(1).get("id").asLong()).isEqualTo(invId);
        assertThat(arr.get(1).get("status").asString()).isEqualTo("ADJUSTED");
    }
}
