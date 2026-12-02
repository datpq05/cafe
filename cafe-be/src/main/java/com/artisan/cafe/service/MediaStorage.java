package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.MediaKind;
import com.artisan.cafe.dto.response.MediaUploadResponse;

public interface MediaStorage {
    MediaUploadResponse store(byte[] bytes, String filename, String contentType, MediaKind kind);
}
