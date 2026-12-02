package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.MediaKind;
import com.artisan.cafe.configuration.AppProperties;
import com.artisan.cafe.dto.response.MediaUploadResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.service.MediaService;
import com.artisan.cafe.service.MediaStorage;
import java.io.IOException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class MediaServiceImpl implements MediaService {

    private final AppProperties props;
    private final MediaStorage storage;
    private final LocalMediaStorage localStorage;

    @Override
    @PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
    public MediaUploadResponse store(MultipartFile file, MediaKind kind) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.MEDIA_INVALID, "Chưa chọn tệp ảnh");
        }
        if (file.getSize() > props.getMedia().getMaxBytes()) {
            throw new AppException(ErrorCode.MEDIA_TOO_LARGE, "Ảnh vượt quá giới hạn cho phép");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new AppException(ErrorCode.MEDIA_INVALID, "Không đọc được tệp ảnh");
        }
        if (bytes.length > props.getMedia().getMaxBytes()) {
            throw new AppException(ErrorCode.MEDIA_TOO_LARGE, "Ảnh vượt quá giới hạn cho phép");
        }
        DetectedType detected = detectByMagicBytes(bytes);
        if (detected == null) {
            throw new AppException(ErrorCode.MEDIA_INVALID, "Chỉ hỗ trợ ảnh JPEG, PNG hoặc WebP hợp lệ");
        }
        String filename = UUID.randomUUID() + "." + detected.ext;
        return storage.store(bytes, filename, detected.contentType, kind);
    }

    @Override
    public MediaFile load(String filename) {
        return localStorage.load(filename);
    }

    private static DetectedType detectByMagicBytes(byte[] b) {
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (b.length >= 8
                && (b[0] & 0xFF) == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return new DetectedType("png", "image/png");
        }
        // JPEG: FF D8 FF
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return new DetectedType("jpg", "image/jpeg");
        }
        // WebP: RIFF....WEBP
        if (b.length >= 12
                && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return new DetectedType("webp", "image/webp");
        }
        return null;
    }

    private static final class DetectedType {
        private final String ext;
        private final String contentType;

        DetectedType(String ext, String contentType) {
            this.ext = ext;
            this.contentType = contentType;
        }
    }
}
