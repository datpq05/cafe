package com.artisan.cafe.dto.response;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class MediaUploadResponse {

    private final String url;
    private final String filename;
    private final String contentType;
    private final long size;
    private final String provider;
    private final String publicId;
    private final Integer width;
    private final Integer height;
}
