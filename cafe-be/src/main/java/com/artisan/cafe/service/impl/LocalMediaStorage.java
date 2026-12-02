package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.MediaKind;
import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.configuration.AppProperties;
import com.artisan.cafe.dto.response.MediaUploadResponse;
import com.artisan.cafe.service.MediaStorage;
import com.artisan.cafe.service.MediaService;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LocalMediaStorage implements MediaStorage {
    private final AppProperties props;

    public MediaService.MediaFile load(String filename) {
        if (filename == null || !filename.matches("^[a-f0-9-]{36}\\.(png|jpg|webp)$")) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Tên tệp ảnh không hợp lệ");
        }
        Path dir = Path.of(props.getMediaDir()).toAbsolutePath().normalize();
        Path file = dir.resolve(filename).normalize();
        if (!file.startsWith(dir) || !Files.isRegularFile(file)) {
            throw new NotFoundException("Không tìm thấy ảnh");
        }
        String type = switch (filename.substring(filename.lastIndexOf('.') + 1)) {
            case "png" -> "image/png";
            case "jpg" -> "image/jpeg";
            case "webp" -> "image/webp";
            default -> "application/octet-stream";
        };
        return new MediaService.MediaFile(new FileSystemResource(file), type);
    }

    @Override
    public MediaUploadResponse store(byte[] bytes, String filename, String contentType, MediaKind kind) {
        try {
            Path dir = Path.of(props.getMediaDir()).toAbsolutePath().normalize();
            Files.createDirectories(dir);
            Path target = dir.resolve(filename).normalize();
            if (!target.startsWith(dir)) {
                throw new IllegalArgumentException("Tên tệp không hợp lệ");
            }
            Files.write(target, bytes);
        } catch (IOException e) {
            throw new IllegalStateException("Không lưu được tệp ảnh", e);
        }
        return new MediaUploadResponse("/api/media/" + filename, filename, contentType, bytes.length,
                "LOCAL", null, null, null);
    }
}
