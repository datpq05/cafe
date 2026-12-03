package com.artisan.cafe;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OpenApiTests extends IntegrationTestBase {

    @Test
    void mediaContractIsDocumented() throws Exception {
        var api = json.readTree(mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        var upload = api.at("/paths/~1api~1admin~1media/post");
        assertThat(upload.path("parameters").toString()).contains("kind", "PRODUCT", "CATEGORY");
        assertThat(upload.path("responses").toString()).contains("201", "413", "502");
        for (String field : List.of("provider", "publicId", "width", "height")) {
            assertThat(api.at("/components/schemas/MediaUploadResponse/properties").has(field)).isTrue();
        }
        assertThat(api.at("/components/schemas/CategoryResponse/properties").has("active")).isTrue();
        assertThat(api.at("/components/schemas/CategoryResponse/properties").has("displayOrder")).isTrue();
    }

    @Test
    void posAddItemsDocumentsRequiredIdempotencyHeader() throws Exception {
        var api = json.readTree(mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        var params = api.path("paths").path("/api/pos/orders/{id}/items").path("post").path("parameters");
        boolean found = false;
        for (var parameter : params) {
            if ("Idempotency-Key".equals(parameter.path("name").asString())) {
                found = parameter.path("required").asBoolean() && "header".equals(parameter.path("in").asString());
            }
        }
        assertThat(found).isTrue();
    }

    @Test
    void customerCanvasFieldsAreDocumented() throws Exception {
        var api = json.readTree(mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        for (String property : List.of("PublicCreateOrderRequest/cupName", "PublicOrderResponse/timeline",
                "PublicOrderResponse/estimatedWaitMinutes", "PublicOrderResponse/estimatedPoints",
                "CustomerProfileResponse/unreadNotificationCount", "CustomerProfileResponse/invoiceEmail",
                "OrderResponse/guestToken", "OrderResponse/pointsDiscount", "CustomerLoyaltyResponse/tierProgressPercent",
                "CustomerLoyaltyResponse/pointsToCheapestReward", "KitchenOrderResponse/pickupAt",
                "EInvoiceResponse/buyerAddress")) {
            String[] parts = property.split("/");
            assertThat(api.at("/components/schemas/" + parts[0] + "/properties").has(parts[1])).as(property).isTrue();
        }
    }

    private static final List<String> PATHS = List.of(
            "/api/menu/products", "/api/menu/products/{id}",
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
            "/api/public/orders/{guestToken}/items", "/api/public/queue", "/api/public/quote",
            "/api/pos/cash-shifts/current", "/api/pos/cash-shifts",
            "/api/pos/cash-shifts/{id}/close", "/api/pos/cash-shifts/{id}/approve",
            "/api/pos/orders/{id}/payments", "/api/pos/orders/{id}/vnpay", "/api/pos/orders/{id}/momo",
            "/api/public/orders/{guestToken}/vnpay", "/api/public/orders/{guestToken}/momo",
            "/api/public/payment-gateways",
            "/api/pos/payments/{id}/cancel",
            "/api/public/vnpay/ipn", "/api/public/vnpay/return",
            "/api/public/momo/ipn", "/api/public/momo/return",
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
            "/api/me/password",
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
            "/api/me/attendances", "/api/me/check-in", "/api/me/check-out",
            "/api/customer/auth/otp", "/api/customer/auth/otp/verify",
            "/api/customer/auth/register", "/api/customer/auth/register/verify", "/api/customer/auth/activate", "/api/customer/auth/activate-link",
            "/api/customer/auth/login", "/api/customer/auth/password/reset",
            "/api/customer/me", "/api/customer/me/password",
            "/api/customer/orders", "/api/customer/orders/{id}",
            "/api/customer/orders/claim", "/api/customer/orders/{id}/reorder",
            "/api/customer/loyalty", "/api/customer/loyalty/history",
            "/api/customer/rewards", "/api/customer/rewards/{id}/redeem", "/api/customer/vouchers",
            "/api/customer/favorites", "/api/customer/favorites/{productId}",
            "/api/customer/notifications", "/api/customer/notifications/read",
            "/api/customer/reviews",
            "/api/pos/customers", "/api/pos/customers/{id}/email", "/api/pos/customers/{id}/activation/resend", "/api/pos/customers/{id}/activation/verify", "/api/pos/orders/{id}/customer",
            "/api/pos/orders/{id}/promotions/available",
            "/api/pos/orders/{id}/promotion", "/api/pos/orders/{id}/benefits", "/api/pos/orders/{id}/points", "/api/pos/orders/{id}/voucher",
            "/api/public/orders/{guestToken}/promotion", "/api/public/orders/{guestToken}/points",
            "/api/public/orders/{guestToken}/voucher",
            "/api/admin/customers", "/api/admin/customers/{id}", "/api/admin/customers/{id}/points",
            "/api/admin/rewards", "/api/admin/rewards/{id}", "/api/admin/tiers",
            "/api/admin/payrolls", "/api/admin/payrolls/{id}",
            "/api/admin/payrolls/{id}/calculate", "/api/admin/payrolls/{id}/finalize",
            "/api/admin/payrolls/{id}/pay", "/api/admin/payrolls/{id}/excel",
            "/api/admin/payslips/{id}", "/api/admin/employees/{id}/advances",
            "/api/me/payslips", "/api/me/payslips/{id}/confirm",
            "/api/admin/payrolls/{id}/payslips/send",
            "/api/me/advance-requests", "/api/admin/advance-requests",
            "/api/admin/advance-requests/{id}/approve", "/api/admin/advance-requests/{id}/reject",
            "/api/admin/dashboard", "/api/admin/orders",
            "/api/admin/reports/sales", "/api/admin/reports/products",
            "/api/admin/reports/customers", "/api/admin/reports/profit",
            "/api/admin/reports/{name}/excel",
            "/api/admin/cash-shifts",
            "/api/admin/cash-transactions", "/api/admin/cash-transactions/{id}/reverse",
            "/api/admin/funds",
            "/api/admin/einvoices", "/api/admin/orders/{id}/einvoice",
            "/api/pos/orders/{id}/einvoice",
            "/api/admin/einvoices/{id}/retry", "/api/admin/einvoices/{id}/adjust",
            "/api/admin/settings", "/api/admin/audit-logs");

    @Test
    void taiLieuApiCoDuDuongDanCuaDonHang() throws Exception {
        String body = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        for (String path : PATHS) {
            assertThat(body).as(path).contains("\"" + path + "\"");
        }
        var paths = json.readTree(body).path("paths");
        var mine = paths.path("/api/me/advance-requests");
        assertThat(mine.has("get") && mine.has("post")).isTrue();
        var approve = paths.path("/api/admin/advance-requests/{id}/approve").path("post");
        assertThat(approve.path("parameters").toString()).contains("\"name\":\"Idempotency-Key\"", "\"in\":\"header\"");
        assertThat(approve.path("responses").path("200").toString()).contains("AdvanceRequestResponse");
    }

    @Test
    void taiLieuApiCoGetYeuCauDoiCaCuaToiVaCoThaoTac() throws Exception {
        var api = json.readTree(mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        var mine = api.at("/paths/~1api~1me~1swaps");
        assertThat(mine.has("get") && mine.has("post")).isTrue();
        assertThat(mine.at("/get/responses/200").toString()).contains("MySwapRequestResponse");
        String schema = api.at("/components/schemas/MySwapRequestResponse").toString();
        assertThat(schema).contains("canAccept", "canDecline", "canCancel");
    }

    @Test
    void taiLieuApiTamUngBatBuocKhoaVaMoTaPhieuChi() throws Exception {
        var api = json.readTree(mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        var advance = api.at("/paths/~1api~1admin~1employees~1{id}~1advances/post");
        var header = advance.path("parameters").valueStream()
                .filter(parameter -> "Idempotency-Key".equals(parameter.path("name").asString()))
                .findFirst().orElseThrow();
        assertThat(header.path("in").asString()).isEqualTo("header");
        assertThat(header.path("required").asBoolean()).isTrue();
        assertThat(header.at("/schema/type").asString()).isEqualTo("string");
        assertThat(header.at("/schema/format").asString()).isEqualTo("uuid");
        assertThat(advance.at("/responses/201").toString()).contains("CashTransactionEntry");
    }

    @Test
    void taiLieuApiMoTaCacTruongMoiCuaB1() throws Exception {
        var api = json.readTree(mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(api.at("/paths/~1api~1admin~1dashboard/get/parameters/0/name").asString()).isEqualTo("period");
        assertThat(api.at("/paths/~1api~1admin~1dashboard/get/parameters/0/schema/default").asString()).isEqualTo("TODAY");
        for (String property : List.of("DashboardResponse/paymentRevenue", "ProductAdminRequest/availableFrom",
                "ProductResponse/availableForSale", "RecipeItemResponse/lineCost", "PublicQueueResponse/servingDetails")) {
            String[] parts = property.split("/");
            assertThat(api.at("/components/schemas/" + parts[0] + "/properties").has(parts[1])).as(property).isTrue();
        }
    }

    @Test
    void taiLieuBaoGiaVaTuyChon() throws Exception {
        var api = json.readTree(mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        var quote = api.at("/paths/~1api~1public~1quote/post");
        assertThat(quote.path("requestBody").toString()).contains("OrderQuoteRequest");
        assertThat(quote.at("/responses/200").toString()).contains("OrderQuoteResponse");
        assertThat(api.at("/components/schemas/ProductResponse/properties/optionGroups").toString())
                .contains("MenuOptionGroupResponse");
    }
}
