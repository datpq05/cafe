package com.artisan.cafe;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.MediaKind;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.service.impl.CloudinaryMediaStorage;
import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CloudinaryMediaStorageTests {
    @Test
    void foldersAndResponse() throws Exception {
        Cloudinary cloud = mock(Cloudinary.class);
        Uploader uploader = mock(Uploader.class);
        when(cloud.uploader()).thenReturn(uploader);
        when(uploader.upload(any(), any(Map.class))).thenReturn(Map.of(
                "secure_url", "https://res.cloudinary.com/demo/image/upload/test",
                "public_id", "cafe/products/unique", "width", 1200, "height", 900));
        var storage = new CloudinaryMediaStorage(cloud, "cafe/");
        byte[] data = {1, 2, 3};
        var result = storage.store(data, "unique.png", "image/png", MediaKind.PRODUCT);
        assertThat(result.getUrl()).startsWith("https://");
        assertThat(result.getFilename()).isEqualTo("unique.png");
        assertThat(result.getContentType()).isEqualTo("image/png");
        assertThat(result.getSize()).isEqualTo(3);
        assertThat(result.getProvider()).isEqualTo("CLOUDINARY");
        assertThat(result.getPublicId()).isEqualTo("cafe/products/unique");
        assertThat(result.getWidth()).isEqualTo(1200);
        assertThat(result.getHeight()).isEqualTo(900);
        verify(uploader).upload(eq(data), eq(Map.of("folder", "cafe/products", "public_id", "unique", "resource_type", "image")));
        storage.store(data, "other.png", "image/png", MediaKind.CATEGORY);
        verify(uploader).upload(eq(data), eq(Map.of("folder", "cafe/categories", "public_id", "other", "resource_type", "image")));
    }

    @Test
    void errorIsSanitized() throws Exception {
        Cloudinary cloud = mock(Cloudinary.class);
        Uploader uploader = mock(Uploader.class);
        when(cloud.uploader()).thenReturn(uploader);
        when(uploader.upload(any(), any(Map.class))).thenThrow(new IOException("secret-key"));
        var storage = new CloudinaryMediaStorage(cloud, "cafe");
        assertThatThrownBy(() -> storage.store(new byte[]{1}, "a.jpg", "image/jpeg", MediaKind.PRODUCT))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.getCode()).isEqualTo(ErrorCode.MEDIA_UPLOAD_FAILED);
                    assertThat(e.getMessage()).doesNotContain("secret-key");
                    assertThat(e.getCause()).isNull();
                });
    }
}
