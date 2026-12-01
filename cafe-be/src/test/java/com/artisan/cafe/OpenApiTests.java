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
            "/api/public/orders/{guestToken}/items", "/api/public/queue");

    @Test
    void taiLieuApiCoDuDuongDanCuaDonHang() throws Exception {
        String body = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        for (String path : PATHS) {
            assertThat(body).as(path).contains("\"" + path + "\"");
        }
    }
}
