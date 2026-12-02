package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.MediaKind;
import com.artisan.cafe.dto.response.MediaUploadResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.service.MediaStorage;
import com.cloudinary.Cloudinary;
import java.util.Map;

public class CloudinaryMediaStorage implements MediaStorage {
    private final Cloudinary cloudinary;
    private final String folder;

    public CloudinaryMediaStorage(Cloudinary cloudinary, String folder) {
        this.cloudinary = cloudinary;
        this.folder = folder.replaceAll("/+$", "");
    }

    @Override
    public MediaUploadResponse store(byte[] bytes, String filename, String contentType, MediaKind kind) {
        String targetFolder = folder + (kind == MediaKind.CATEGORY ? "/categories" : "/products");
        String publicId = filename.substring(0, filename.lastIndexOf('.'));
        try {
            Map<?, ?> result = cloudinary.uploader().upload(bytes, Map.of(
                    "folder", targetFolder, "public_id", publicId, "resource_type", "image"));
            String url = (String) result.get("secure_url");
            String id = (String) result.get("public_id");
            Number width = (Number) result.get("width");
            Number height = (Number) result.get("height");
            if (url == null || !url.startsWith("https://") || id == null || width == null || height == null) {
                throw new IllegalStateException("Phản hồi tải ảnh không hợp lệ");
            }
            return new MediaUploadResponse(url, filename, contentType, bytes.length, "CLOUDINARY",
                    id, width.intValue(), height.intValue());
        } catch (Exception e) {
            // Không nối exception của SDK: thông báo có thể chứa URL cấu hình hoặc khóa.
            throw new AppException(ErrorCode.MEDIA_UPLOAD_FAILED, "Không tải được ảnh lên dịch vụ lưu trữ");
        }
    }
}
