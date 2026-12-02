package com.artisan.cafe.controller;

import com.artisan.cafe.dto.response.MediaUploadResponse;
import com.artisan.cafe.common.enums.MediaKind;
import com.artisan.cafe.service.MediaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
public class MediaController {

    private final MediaService service;

    @PostMapping(value = "/api/admin/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
    @Operation(summary = "Tải ảnh món hoặc danh mục (PRODUCT_MANAGE)",
            responses = {@ApiResponse(responseCode = "201", description = "Đã tải ảnh"),
                    @ApiResponse(responseCode = "400", description = "MEDIA_INVALID"),
                    @ApiResponse(responseCode = "413", description = "MEDIA_TOO_LARGE"),
                    @ApiResponse(responseCode = "502", description = "MEDIA_UPLOAD_FAILED")})
    public MediaUploadResponse upload(@RequestParam(value = "file", required = false) MultipartFile file,
                                      @RequestParam(defaultValue = "PRODUCT") MediaKind kind) {
        return service.store(file, kind);
    }

    @GetMapping("/api/media/{file}")
    public ResponseEntity<Resource> read(@PathVariable("file") String file) {
        MediaService.MediaFile loaded = service.load(file);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, loaded.getContentType())
                .header("X-Content-Type-Options", "nosniff")
                .body(loaded.getResource());
    }
}
