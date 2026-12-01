package com.artisan.cafe;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OpenApiTests extends IntegrationTestBase {

    private static final List<String> PATHS = List.of(
            "/api/pos/approvals",
            "/api/pos/tables", "/api/pos/tables/{id}/clean",
            "/api/pos/reservations", "/api/pos/reservations/{id}",
            "/api/pos/orders", "/api/pos/orders/{id}",
            "/api/pos/orders/{id}/items", "/api/pos/orders/{id}/items/{itemId}",
            "/api/pos/orders/{id}/items/{itemId}/cancel", "/api/pos/orders/{id}/items/{itemId}/start",
            "/api/pos/orders/{id}/confirm", "/api/pos/orders/{id}/complete",
            "/api/pos/orders/{id}/start", "/api/pos/orders/{id}/ready", "/api/pos/orders/{id}/cancel",
            "/api/pos/orders/{id}/move", "/api/pos/orders/{id}/split", "/api/pos/orders/{id}/merge",
            "/api/pos/kitchen",
            "/api/public/tables/{qrToken}", "/api/public/orders", "/api/public/orders/{guestToken}",
            "/api/public/orders/{guestToken}/items", "/api/public/queue",
            "/api/pos/cash-shifts/current", "/api/pos/cash-shifts",
            "/api/pos/cash-shifts/{id}/close", "/api/pos/cash-shifts/{id}/approve",
            "/api/pos/orders/{id}/payments", "/api/pos/orders/{id}/vnpay",
            "/api/public/orders/{guestToken}/vnpay", "/api/pos/payments/{id}/cancel",
            "/api/public/vnpay/ipn", "/api/public/vnpay/return",
            "/api/pos/payments/{id}/refunds", "/api/pos/orders/{id}/discounts/manual",
            "/api/pos/orders/{id}/invoice", "/api/pos/invoices",
            "/api/admin/payments/review",
            "/api/admin/categories", "/api/admin/categories/{id}", "/api/admin/categories/order",
            "/api/admin/products", "/api/admin/products/{id}", "/api/admin/products/{id}/duplicate",
            "/api/admin/products/{id}/status",
            "/api/admin/option-groups", "/api/admin/option-groups/{id}",
            "/api/admin/option-values", "/api/admin/option-values/{id}",
            "/api/admin/variants/{id}/recipe", "/api/admin/option-values/{id}/recipe",
            "/api/admin/promotions", "/api/admin/promotions/{id}", "/api/admin/promotions/{id}/active",
            "/api/admin/media", "/api/media/{file}",
            "/api/admin/ingredients", "/api/admin/ingredients/suggestions", "/api/admin/ingredients/{id}",
            "/api/admin/ingredients/{id}/movements", "/api/admin/ingredients/{id}/purchase-units",
            "/api/admin/stock-documents", "/api/admin/stock-documents/{id}",
            "/api/admin/stock-documents/{id}/submit", "/api/admin/stock-documents/{id}/post",
            "/api/admin/stock-documents/{id}/cancel",
            "/api/admin/stock/waste-report",
            "/api/admin/suppliers", "/api/admin/suppliers/{id}",
            "/api/admin/suppliers/debts", "/api/admin/suppliers/{id}/payments",
            "/api/admin/employees", "/api/admin/employees/{id}",
            "/api/admin/employees/{id}/reset-password", "/api/admin/employees/{id}/terminate",
            "/api/admin/employees/{id}/compensations",
            "/api/me/password", "/api/me/pin",
            "/api/admin/roles", "/api/admin/roles/{id}", "/api/admin/permissions",
            "/api/admin/shift-templates", "/api/admin/shift-templates/{id}",
            "/api/admin/schedule", "/api/admin/schedule/cells",
            "/api/admin/schedule/copy-week", "/api/admin/schedule/publish",
            "/api/me/schedule",
            "/api/admin/swaps", "/api/me/swaps",
            "/api/me/swaps/{id}/accept", "/api/me/swaps/{id}/decline", "/api/me/swaps/{id}/cancel",
            "/api/admin/swaps/{id}/approve", "/api/admin/swaps/{id}/reject",
            "/api/admin/leaves", "/api/me/leaves",
            "/api/admin/leaves/{id}/approve", "/api/admin/leaves/{id}/reject",
            "/api/admin/attendances", "/api/admin/attendances/{id}",
            "/api/admin/attendances/approve-day", "/api/admin/attendances/{id}/overtime",
            "/api/me/attendances", "/api/me/check-in", "/api/me/check-out");

    @Test
    void taiLieuApiCoDuDuongDanCuaDonHang() throws Exception {
        String body = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        for (String path : PATHS) {
            assertThat(body).as(path).contains("\"" + path + "\"");
        }
    }
}
