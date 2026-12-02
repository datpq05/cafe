package com.artisan.cafe.service;

import com.artisan.cafe.dto.response.MediaUploadResponse;
import com.artisan.cafe.common.enums.MediaKind;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

public interface MediaService {

    MediaUploadResponse store(MultipartFile file, MediaKind kind);

    MediaFile load(String filename);

    @Getter
    @AllArgsConstructor
    final class MediaFile {
        private final Resource resource;
        private final String contentType;
    }
}
