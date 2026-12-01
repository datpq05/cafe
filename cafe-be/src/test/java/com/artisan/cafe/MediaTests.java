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

    @BeforeAll
    void init() throws Exception {
        seedCatalog();
        fixtures.employee(Fixtures.unique("MED"), "quanly_media", PASSWORD, null, "MANAGER");
        managerToken = fixtures.token("quanly_media", PASSWORD);
    }

    @Test
    void taiAnhHopLeVaTuChoiAnhGiaDuoiHoacQua2Mb() throws Exception {
        // Ảnh PNG hợp lệ (header PNG chuẩn)
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D};
        MockMultipartFile validPng = new MockMultipartFile("file", "latte.png", "image/png", pngHeader);

        JsonNode uploaded = tree(mvc.perform(multipart("/api/admin/media").file(validPng)
                        .header("Authorization", managerToken))
                .andExpect(status().isCreated())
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
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        // File quá 2 MB -> 400
        byte[] oversized = new byte[2 * 1024 * 1024 + 10];
        System.arraycopy(pngHeader, 0, oversized, 0, pngHeader.length);
        MockMultipartFile tooBig = new MockMultipartFile("file", "big.png", "image/png", oversized);
        mvc.perform(multipart("/api/admin/media").file(tooBig)
                        .header("Authorization", managerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        // Chặn đọc đường dẫn lạ
        mvc.perform(get("/api/media/..%2Fapplication.yaml"))
                .andExpect(status().isBadRequest());
    }
}
