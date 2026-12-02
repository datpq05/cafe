package com.artisan.cafe;

import com.artisan.cafe.support.Fixtures;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MediaTests extends OrderTestBase {

    private String managerToken;
    private String cashierToken;

    @BeforeAll
    void init() throws Exception {
        seedCatalog();
        fixtures.employee(Fixtures.unique("MED"), "quanly_media", PASSWORD, null, "MANAGER");
        managerToken = fixtures.token("quanly_media", PASSWORD);
        fixtures.employee(Fixtures.unique("MED"), "cashier_media", PASSWORD, null, "CASHIER");
        cashierToken = fixtures.token("cashier_media", PASSWORD);
    }

    @Test
    void taiAnhHopLeVaTuChoiAnhGiaDuoiHoacQua5Mb() throws Exception {
        // Ảnh PNG hợp lệ (header PNG chuẩn)
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D};
        MockMultipartFile validPng = new MockMultipartFile("file", "latte.png", "image/png", pngHeader);

        JsonNode uploaded = tree(mvc.perform(multipart("/api/admin/media").file(validPng)
                        .header("Authorization", managerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.provider").value("LOCAL"))
                .andExpect(jsonPath("$.publicId").doesNotExist())
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.url").isNotEmpty()));

        String url = uploaded.get("url").asString();
        mvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(pngHeader));

        // Ảnh giả đuôi .png chứa text/HTML -> 400
        MockMultipartFile fakePng = new MockMultipartFile("file", "evil.png", "image/png",
                "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/admin/media").file(fakePng)
                        .header("Authorization", managerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEDIA_INVALID"));

        mvc.perform(multipart("/api/admin/media").header("Authorization", managerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEDIA_INVALID"));

        byte[] boundary = new byte[5 * 1024 * 1024];
        System.arraycopy(pngHeader, 0, boundary, 0, pngHeader.length);
        mvc.perform(multipart("/api/admin/media?kind=CATEGORY")
                        .file(new MockMultipartFile("file", "boundary.png", "image/png", boundary))
                        .header("Authorization", managerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.size").value(boundary.length));

        // File quá 5 MiB -> 413
        byte[] oversized = new byte[5 * 1024 * 1024 + 10];
        System.arraycopy(pngHeader, 0, oversized, 0, pngHeader.length);
        MockMultipartFile tooBig = new MockMultipartFile("file", "big.png", "image/png", oversized);
        mvc.perform(multipart("/api/admin/media").file(tooBig)
                        .header("Authorization", managerToken))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("MEDIA_TOO_LARGE"));

        mvc.perform(multipart("/api/admin/media").file(validPng).header("Authorization", cashierToken))
                .andExpect(status().isForbidden());

        // Chặn đọc đường dẫn lạ
        mvc.perform(get("/api/media/..%2Fapplication.yaml"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void danhMucTraTrangThaiVaThuTu() throws Exception {
        mvc.perform(get("/api/admin/categories").header("Authorization", managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].active").isBoolean())
                .andExpect(jsonPath("$[0].displayOrder").isNumber());
        mvc.perform(get("/api/menu/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].active").value(true))
                .andExpect(jsonPath("$[0].displayOrder").isNumber());
    }
}
