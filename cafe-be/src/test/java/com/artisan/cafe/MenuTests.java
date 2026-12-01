package com.artisan.cafe;

import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MenuTests extends IntegrationTestBase {

    @Test
    void xemThucDonKhongCanDangNhap() throws Exception {
        mvc.perform(get("/api/menu/categories")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].name").value("Cà phê"));
        mvc.perform(get("/api/menu/products")).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[0].sku").value("A1"))
                .andExpect(jsonPath("$.items[1].status").value("SOLD_OUT"))
                .andExpect(jsonPath("$.items[0].variants.length()").value(2)) // size ngừng bán bị ẩn
                .andExpect(jsonPath("$.items[0].variants[0].price").value(49000));
    }

    @Test
    void locVaPhanTrang() throws Exception {
        mvc.perform(get("/api/menu/products").param("q", "LATTE")).andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/menu/products").param("q", "xỉu")).andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/menu/products").param("q", "100%")).andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/menu/products").param("q", "%")).andExpect(jsonPath("$.total").value(1)); // % là ký tự thường
        mvc.perform(get("/api/menu/products").param("categoryId", "999")).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/menu/products").param("size", "2").param("page", "1"))
                .andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.total").value(3));
        mvc.perform(get("/api/menu/products").param("size", "100000")).andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void monNgungBanHoacKhongCo() throws Exception {
        mvc.perform(get("/api/menu/products/999999")).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(get("/api/menu/products/" + ownerValue("SELECT id FROM products WHERE sku = 'A3'"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/menu/products/abc")).andExpect(status().isBadRequest());
    }

    @Test
    void chiChoPhepNguonFeDaKhaiBao() throws Exception {
        mvc.perform(options("/api/menu/products").header("Origin", "http://localhost:5173").header("Access-Control-Request-Method", "GET"))
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
        mvc.perform(options("/api/menu/products").header("Origin", "http://la.example").header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    @Test
    void coTaiLieuApi() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andExpect(jsonPath("$.paths['/api/auth/login']").exists());
    }
}
