package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.configuration.AppProperties;
import com.artisan.cafe.dto.response.MediaUploadResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.service.MediaService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class MediaServiceImpl implements MediaService {

    private static final long MAX_BYTES = 2L * 1024 * 1024;
    private static final Pattern SAFE_NAME = Pattern.compile("^[a-f0-9-]{36}\\.(png|jpg|webp)$");

    private final AppProperties props;

    @Override
    @PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
    public MediaUploadResponse store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Chưa chọn tệp ảnh");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Ảnh vượt quá giới hạn 2 MB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Không đọc được tệp ảnh");
        }
        if (bytes.length > MAX_BYTES) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Ảnh vượt quá giới hạn 2 MB");
        }
        DetectedType detected = detectByMagicBytes(bytes);
        if (detected == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Chỉ hỗ trợ ảnh JPEG, PNG hoặc WebP hợp lệ");
        }
        String filename = UUID.randomUUID() + "." + detected.ext;
        try {
            Path dir = Path.of(props.getMediaDir()).toAbsolutePath().normalize();
            Files.createDirectories(dir);
            Path target = dir.resolve(filename).normalize();
            if (!target.startsWith(dir)) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Tên tệp không hợp lệ");
            }
            Files.write(target, bytes);
        } catch (IOException e) {
            throw new IllegalStateException("Không lưu được tệp ảnh", e);
        }
        return new MediaUploadResponse("/api/media/" + filename, filename, detected.contentType, bytes.length);
    }

    @Override
    public MediaFile load(String filename) {
        if (filename == null || !SAFE_NAME.matcher(filename).matches()) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Tên tệp ảnh không hợp lệ");
        }
        Path dir = Path.of(props.getMediaDir()).toAbsolutePath().normalize();
        Path file = dir.resolve(filename).normalize();
        if (!file.startsWith(dir) || !Files.isRegularFile(file)) {
            throw new NotFoundException("Không tìm thấy ảnh");
        }
        String contentType = switch (filename.substring(filename.lastIndexOf('.') + 1)) {
            case "png" -> "image/png";
            case "jpg" -> "image/jpeg";
            case "webp" -> "image/webp";
            default -> "application/octet-stream";
        };
        return new MediaFile(new FileSystemResource(file), contentType);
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
