package com.artisan.cafe.configuration;

import com.artisan.cafe.service.MediaStorage;
import com.artisan.cafe.service.impl.CloudinaryMediaStorage;
import com.artisan.cafe.service.impl.LocalMediaStorage;
import com.cloudinary.Cloudinary;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
public class MediaStorageConfig {
    @Bean
    @Primary
    MediaStorage mediaStorage(AppProperties properties, LocalMediaStorage local) {
        String url = properties.getMedia().getCloudinaryUrl();
        if (url == null || url.isBlank()) {
            return local;
        }
        try {
            return new CloudinaryMediaStorage(new Cloudinary(url), properties.getMedia().getCloudinaryFolder());
        } catch (RuntimeException e) {
            throw new IllegalStateException("Cấu hình Cloudinary không hợp lệ");
        }
    }
}
