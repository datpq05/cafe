package com.artisan.cafe.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SettingReader {

    private final JdbcClient jdbc;

    /** Cài đặt jsonb dạng true/false; thiếu hoặc null thì dùng giá trị mặc định. */
    public boolean bool(String key, boolean fallback) {
        return jdbc.sql("SELECT value #>> '{}' FROM settings WHERE key = :key").param("key", key)
                .query(String.class).optional().map(Boolean::parseBoolean).orElse(fallback);
    }

    public int integer(String key, int fallback) {
        return jdbc.sql("SELECT value #>> '{}' FROM settings WHERE key = :key").param("key", key)
                .query(String.class).optional().map(v -> {
                    try {
                        return Integer.parseInt(v);
                    } catch (NumberFormatException e) {
                        return fallback;
                    }
                }).orElse(fallback);
    }
}
