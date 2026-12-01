package com.artisan.cafe.controller;

import com.artisan.cafe.dto.response.MediaUploadResponse;
import com.artisan.cafe.service.MediaService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
    public MediaUploadResponse upload(@RequestParam("file") MultipartFile file) {
        return service.store(file);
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
